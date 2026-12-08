package com.ieltspath.content.application.usecase;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.content.application.result.QuestionDetailResult;
import com.ieltspath.content.application.service.ShortWritingSpec;
import com.ieltspath.content.domain.aggregate.KnowledgePoint;
import com.ieltspath.content.domain.aggregate.Question;
import com.ieltspath.content.domain.entity.QuestionKnowledgePoint;
import com.ieltspath.content.domain.entity.QuestionVersion;
import com.ieltspath.content.domain.exception.QuestionDifficultyRequiredForPublicationException;
import com.ieltspath.content.domain.exception.QuestionNotFoundException;
import com.ieltspath.content.domain.exception.QuestionVersionNotFoundException;
import com.ieltspath.content.domain.exception.QuestionVersionNotPublishableException;
import com.ieltspath.content.domain.exception.QuestionVersionStateException;
import com.ieltspath.content.domain.exception.ShortWritingInvalidException;
import com.ieltspath.content.domain.vo.PublicationStatus;
import com.ieltspath.content.domain.repository.KnowledgePointRepository;
import com.ieltspath.content.domain.repository.QuestionRepository;
import com.ieltspath.content.domain.vo.QuestionType;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional
public class PublishQuestionVersionUseCase {
    private final QuestionRepository questions;
    private final ObjectMapper objectMapper;
    /** Resolves the codes of the knowledge points a question version is mapped to; empty when none can be read. */
    private final Function<Collection<UUID>, List<KnowledgePoint>> knowledgePointLookup;

    /**
     * The knowledge point repository is looked up lazily and optionally so a context that never publishes a short
     * writing prompt does not need it; without it a short writing prompt is refused, never accepted unchecked.
     */
    @Autowired
    public PublishQuestionVersionUseCase(QuestionRepository questions, ObjectMapper objectMapper,
                                         ObjectProvider<KnowledgePointRepository> knowledgePoints) {
        this(questions, objectMapper, ids -> {
            KnowledgePointRepository repository = knowledgePoints.getIfAvailable();
            return repository == null ? List.<KnowledgePoint>of() : repository.findByIds(ids);
        });
    }

    public PublishQuestionVersionUseCase(QuestionRepository questions, ObjectMapper objectMapper,
                                         KnowledgePointRepository knowledgePoints) {
        this(questions, objectMapper, knowledgePoints::findByIds);
    }

    public PublishQuestionVersionUseCase(QuestionRepository questions, ObjectMapper objectMapper) {
        this(questions, objectMapper, ids -> List.<KnowledgePoint>of());
    }

    private PublishQuestionVersionUseCase(QuestionRepository questions, ObjectMapper objectMapper,
                                          Function<Collection<UUID>, List<KnowledgePoint>> knowledgePointLookup) {
        this.questions = questions;
        this.objectMapper = objectMapper;
        this.knowledgePointLookup = knowledgePointLookup;
    }

    public QuestionDetailResult execute(UUID questionId, UUID versionId) {
        Question question = questions.findByIdForUpdate(questionId)
                .orElseThrow(() -> new QuestionNotFoundException(questionId));
        QuestionVersion version = question.getVersions().stream().filter(v -> v.getId().equals(versionId))
                .findFirst().orElseThrow(() -> new QuestionVersionNotFoundException(versionId));
        if (version.getStatus() != PublicationStatus.DRAFT) {
            throw new QuestionVersionStateException("Chỉ xuất bản được phiên bản câu hỏi nháp");
        }
        if (version.getDifficulty() == null) throw new QuestionDifficultyRequiredForPublicationException();
        validate(question.getQuestionType(), version);
        question.publishVersion(versionId);
        return QuestionDetailResult.from(questions.save(question));
    }

    private void validate(QuestionType questionType, QuestionVersion version) {
        try {
            JsonNode spec = objectMapper.readTree(version.getAnswerSpecJson());
            if (spec == null || !spec.isObject()) throw new QuestionVersionNotPublishableException();
            String type = spec.path("type").asText("CHOICE");
            if (questionType == QuestionType.ESSAY || "ESSAY".equals(type)) {
                validateEssay(questionType, spec, version);
            } else if ("CHOICE".equals(type)) {
                JsonNode correct = spec.path("correct");
                if (!correct.isTextual() || correct.asText().isBlank()) throw new QuestionVersionNotPublishableException();
                if (version.getOptions().stream().noneMatch(option -> option.optionKey().equals(correct.asText()))) {
                    throw new QuestionVersionNotPublishableException();
                }
            } else if ("FILL".equals(type)) {
                JsonNode accepted = spec.path("accepted");
                if (!accepted.isArray() || accepted.isEmpty()) throw new QuestionVersionNotPublishableException();
                for (JsonNode answer : accepted) {
                    if (!answer.isTextual() || answer.asText().isBlank()) throw new QuestionVersionNotPublishableException();
                }
            } else {
                throw new QuestionVersionNotPublishableException();
            }
        } catch (QuestionVersionNotPublishableException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new QuestionVersionNotPublishableException();
        }
    }

    public void validateForPublishing(QuestionType questionType, QuestionVersion version) {
        validate(questionType, version);
    }

    private void validateEssay(QuestionType questionType, JsonNode spec, QuestionVersion version) {
        if (questionType != QuestionType.ESSAY || !"ESSAY".equals(spec.path("type").asText())) {
            throw new QuestionVersionNotPublishableException();
        }
        if (ShortWritingSpec.isShort(spec)) {
            validateShort(spec, version);
            return;
        }
        String task = spec.path("task").asText();
        JsonNode passBand = spec.path("passBand");
        if (!("TASK_1".equals(task) || "TASK_2".equals(task)) || !passBand.isNumber()) {
            throw new QuestionVersionNotPublishableException();
        }
        BigDecimal band = passBand.decimalValue();
        if (band.compareTo(BigDecimal.valueOf(4)) < 0 || band.compareTo(BigDecimal.valueOf(9)) > 0
                || band.remainder(new BigDecimal("0.5")).signum() != 0) {
            throw new QuestionVersionNotPublishableException();
        }
        if ("TASK_1".equals(task)) {
            String facts = spec.path("chartFacts").asText();
            if (facts.length() < 1 || facts.length() > 2000) throw new QuestionVersionNotPublishableException();
        }
    }

    /** A checklist item names a knowledge point the question is mapped to; the spec has no pass band. */
    private void validateShort(JsonNode spec, QuestionVersion version) {
        List<UUID> mapped = version.getKnowledgePoints().stream().map(QuestionKnowledgePoint::getKnowledgePointId)
                .distinct().toList();
        Set<String> codes = mapped.isEmpty() ? Set.of() : knowledgePointLookup.apply(mapped).stream()
                .map(KnowledgePoint::getCode).collect(Collectors.toSet());
        ShortWritingSpec.Problem problem = ShortWritingSpec.problem(spec, codes);
        if (problem != null) throw new ShortWritingInvalidException(problem.code(), problem.message());
    }
}
