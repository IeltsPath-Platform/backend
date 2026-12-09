package com.ieltspath.content.application.result;

import com.ieltspath.content.domain.vo.AssetType;
import com.ieltspath.content.domain.vo.AccessTier;
import com.ieltspath.content.domain.vo.BlockType;
import com.ieltspath.content.domain.vo.LessonBlockKind;
import com.ieltspath.content.domain.vo.Skill;

import java.util.List;
import java.util.UUID;

/**
 * A published lesson with its blocks in order. Exercise questions carry the answer spec and explanation, so this is
 * for services only and must never reach a learner unchanged. JSON values ({@code optionsJson},
 * {@code answerSpecJson}) are kept as stored. {@code skill} is the skill of the lesson's topic.
 */
public record LessonContentResult(
        UUID lessonId,
        UUID topicId,
        String code,
        String title,
        String summary,
        int sortOrder,
        List<UUID> knowledgePointIds,
        List<Block> blocks,
        Skill skill,
        List<Skill> skills,
        UUID courseId,
        Integer skillPosition
) {
    public LessonContentResult {
        skills = skills.stream().filter(s -> s != Skill.ALL).distinct().sorted().toList();
        skill = skill != null ? skill : skills.size() == 1 ? skills.getFirst() : null;
    }

    public LessonContentResult(UUID lessonId, UUID topicId, String code, String title, String summary, int sortOrder,
                               List<UUID> knowledgePointIds, List<Block> blocks, Skill skill, List<Skill> skills) {
        this(lessonId, topicId, code, title, summary, sortOrder, knowledgePointIds, blocks, skill, skills, null, null);
    }

    public LessonContentResult(UUID lessonId, UUID topicId, String code, String title, String summary, int sortOrder,
                               List<UUID> knowledgePointIds, List<Block> blocks, Skill skill) {
        this(lessonId, topicId, code, title, summary, sortOrder, knowledgePointIds, blocks, skill,
                skill == null ? List.of() : List.of(skill));
    }

    public LessonContentResult withBlocks(List<Block> newBlocks) {
        return new LessonContentResult(lessonId, topicId, code, title, summary, sortOrder, knowledgePointIds, newBlocks,
                skill, skills, courseId, skillPosition);
    }

    /**
     * Only the field matching {@code blockType} is set; the others are null. {@code blockKind} is set for
     * {@code EXERCISE} blocks once the use case has classified them. {@code knowledgePointIds} are the knowledge
     * points a TEXT block teaches, or those its questions measure for an EXERCISE block; empty otherwise.
     */
    public record Block(
            UUID blockId,
            BlockType blockType,
            LessonBlockKind blockKind,
            int sortOrder,
            String textContent,
            Asset asset,
            List<UUID> vocabularySenseIds,
            List<Question> questions,
            List<UUID> knowledgePointIds
    ) {
        public Block withBlockKind(LessonBlockKind kind) {
            return new Block(blockId, blockType, kind, sortOrder, textContent, asset, vocabularySenseIds, questions,
                    knowledgePointIds);
        }

        public Block withAsset(Asset newAsset) {
            return new Block(blockId, blockType, blockKind, sortOrder, textContent, newAsset, vocabularySenseIds,
                    questions, knowledgePointIds);
        }

        public Block withQuestions(List<Question> newQuestions) {
            return new Block(blockId, blockType, blockKind, sortOrder, textContent, asset, vocabularySenseIds,
                    newQuestions, knowledgePointIds);
        }
    }

    /** {@code mediaUrl} is set for media assets once the use case has checked the stored reference. */
    public record Asset(UUID id, AssetType assetType, String textContent, String mediaReference,
                        Integer durationSeconds, String mediaUrl, AccessTier accessTier) {
        public Asset(UUID id, AssetType assetType, String textContent, String mediaReference,
                     Integer durationSeconds, String mediaUrl) {
            this(id, assetType, textContent, mediaReference, durationSeconds, mediaUrl, AccessTier.PUBLIC);
        }
        public Asset withMediaUrl(String url) {
            return new Asset(id, assetType, textContent, mediaReference, durationSeconds, url, accessTier);
        }
    }

    /**
     * {@code spec} holds the answer-spec facts used to classify the block. {@code assets} are the images attached to
     * the question version; {@code mediaUrl} is set once the use case has checked the stored reference.
     * {@code questionId} is the question every one of its versions shares, so a consumer can tell a rewritten version
     * from a different prompt.
     */
    public record Question(
            UUID questionVersionId,
            int sortOrder,
            String stem,
            String optionsJson,
            String answerSpecJson,
            String explanation,
            String hint,
            List<UUID> knowledgePointIds,
            LessonBlockKind.QuestionSpec spec,
            List<QuestionAsset> assets,
            UUID questionId
    ) {
        public Question(UUID questionVersionId, int sortOrder, String stem, String optionsJson, String answerSpecJson,
                        String explanation, String hint, List<UUID> knowledgePointIds,
                        LessonBlockKind.QuestionSpec spec, List<QuestionAsset> assets) {
            this(questionVersionId, sortOrder, stem, optionsJson, answerSpecJson, explanation, hint, knowledgePointIds,
                    spec, assets, null);
        }

        public Question withAssets(List<QuestionAsset> newAssets) {
            return new Question(questionVersionId, sortOrder, stem, optionsJson, answerSpecJson, explanation, hint,
                    knowledgePointIds, spec, newAssets, questionId);
        }
    }

    public record QuestionAsset(UUID assetId, AssetType assetType, String mediaReference, String mediaUrl,
                                String altText, int sortOrder) {
        public QuestionAsset withMediaUrl(String url) {
            return new QuestionAsset(assetId, assetType, mediaReference, url, altText, sortOrder);
        }
    }
}
