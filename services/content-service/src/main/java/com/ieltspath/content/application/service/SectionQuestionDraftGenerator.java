package com.ieltspath.content.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ieltspath.content.application.port.AiDraftGenerator;
import com.ieltspath.content.application.port.ContentGenerationException;
import com.ieltspath.content.application.port.ContentGenerationPort;
import com.ieltspath.content.application.port.LearningContentReader;
import com.ieltspath.content.application.port.QuestionStemReader;
import com.ieltspath.content.application.port.SectionKnowledgePointReader;
import com.ieltspath.content.application.result.GenerationOutcome;
import com.ieltspath.content.application.result.PackageVersionContentResult;
import com.ieltspath.content.application.result.SectionQuestionRules;
import com.ieltspath.content.application.usecase.RequestSectionQuestionDraftUseCase;
import com.ieltspath.content.domain.aggregate.AiDraft;
import com.ieltspath.content.domain.aggregate.ErrorType;
import com.ieltspath.content.domain.repository.ErrorTypeRepository;
import com.ieltspath.content.domain.vo.DraftKind;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

/** Asks the model for questions on one Reading passage or Listening transcript of a test and keeps those that pass. */
@Component
public class SectionQuestionDraftGenerator implements AiDraftGenerator {
    private static final Logger log = LoggerFactory.getLogger(SectionQuestionDraftGenerator.class);
    /** Questions of the section shown to the model so that it does not repeat them. */
    private static final int MAX_SHOWN_QUESTIONS = 30;

    private final ContentGenerationPort model;
    private final LearningContentReader content;
    private final ObjectMapper json;
    private final SourceQuestionWriter writer;
    private final SectionKnowledgePointReader knowledgePoints;
    private final ErrorTypeRepository errorTypes;
    private final QuestionStemReader stems;

    public SectionQuestionDraftGenerator(ContentGenerationPort model, LearningContentReader content, ObjectMapper json,
                                         SectionQuestionRules rules, SectionKnowledgePointReader knowledgePoints,
                                         ErrorTypeRepository errorTypes, QuestionStemReader stems) {
        this.model = model;
        this.content = content;
        this.json = json;
        this.writer = new SourceQuestionWriter(json, rules);
        this.knowledgePoints = knowledgePoints;
        this.errorTypes = errorTypes;
        this.stems = stems;
    }

    @Override
    public DraftKind kind() {
        return DraftKind.SECTION_QUESTIONS;
    }

    @Override
    public GenerationOutcome generate(AiDraft draft) {
        RequestSectionQuestionDraftUseCase.StoredRequest request = read(draft.getRequestJson());
        PackageVersionContentResult version = content.packageVersionContent(request.versionId()).orElse(null);
        List<PackageVersionContentResult.Item> current = version == null ? List.of() : version.sections().stream()
                .filter(section -> section.sectionId().equals(request.sectionId())).findFirst()
                .map(PackageVersionContentResult.Section::items).orElse(List.of());
        ArrayNode shown = json.createArrayNode();
        for (PackageVersionContentResult.Item item : current.stream().limit(MAX_SHOWN_QUESTIONS).toList()) {
            ObjectNode entry = shown.addObject().put("stem", item.stem());
            entry.set("answerSpec", parse(item.answerSpecJson()));
        }
        List<KnownQuestion> existing = current.stream()
                .map(item -> KnownQuestion.ofStored(item.stem(), item.optionsJson(), item.answerSpecJson())).toList();

        var prompted = new SourceQuestionPromptBuilder.Request(
                request.source().type(), request.source().text(), request.sectionInstructions(), request.instructions(),
                request.skill(), request.questionType(), request.count(), null,
                knowledgePoints.eligible(request.packageId(), request.skill()));
        List<ErrorType> codes = WrongOptionCodes.offered(errorTypes, request.skill(), request.questionType());
        String prompt = SourceQuestionPromptBuilder.build(json, prompted, shown, codes);
        var reply = model.generate(prompt);
        SourceQuestionWriter.Written written = writer.write(reply.text(), new SourceQuestionWriter.Context(
                request.questionType(), request.skill(), request.source().text(), existing, request.count(),
                prompted.points().stream().map(SectionKnowledgePointReader.Point::id).toList(),
                codes.stream().map(ErrorType::getCode).collect(Collectors.toSet()), stems::questionsOf));

        // Only ids, counts and reason codes are logged: the source and the reply may carry what the author did not mean to share.
        log.info("Section question draft {} received {}, kept {}, rejected by reason {}", draft.getId(), written.received(),
                written.accepted().size(), written.reasons());
        if (written.accepted().isEmpty()) {
            throw new ContentGenerationException("NO_USABLE_ITEMS", "Phản hồi của AI không có câu hỏi dùng được");
        }
        ObjectNode result = json.createObjectNode().put("requested", request.count()).put("revision", 0);
        result.set("items", written.accepted());
        result.set("rejected", written.rejected());
        return new GenerationOutcome(write(result), reply.model(), SourceQuestionPromptBuilder.VERSION);
    }

    private RequestSectionQuestionDraftUseCase.StoredRequest read(String request) {
        try {
            return json.readValue(request, RequestSectionQuestionDraftUseCase.StoredRequest.class);
        } catch (JsonProcessingException invalid) {
            throw new ContentGenerationException(ContentGenerationException.FAILED, "Không đọc được yêu cầu đã lưu");
        }
    }

    private JsonNode parse(String value) {
        try {
            return json.readTree(value);
        } catch (Exception invalid) {
            return json.getNodeFactory().nullNode();
        }
    }

    private String write(JsonNode value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
