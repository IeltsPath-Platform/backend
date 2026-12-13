package com.ieltspath.content.application.result;

import com.ieltspath.content.domain.vo.AccessTier;
import com.ieltspath.content.domain.vo.PlacementPool;
import com.ieltspath.content.domain.vo.PackageType;
import com.ieltspath.content.domain.vo.Skill;

import java.util.List;
import java.util.UUID;

/**
 * A package version with sections, items, answer specs and knowledge point mappings, for services that grade or
 * deliver it, or for author preview. JSON values ({@code rulesJson}, {@code optionsJson}, {@code answerSpecJson}) are
 * kept as stored. {@code title} is the package's own title, so a consumer can say which test the learner took.
 */
public record PackageVersionContentResult(
        UUID packageVersionId,
        UUID packageId,
        PackageType packageType,
        UUID topicId,
        String rulesJson,
        List<Section> sections,
        PlacementPool placementPool,
        String requiredFeatureKey,
        String title
) {
    public PackageVersionContentResult(UUID packageVersionId, UUID packageId, PackageType packageType,
                                       UUID topicId, String rulesJson, List<Section> sections,
                                       PlacementPool placementPool, String requiredFeatureKey) {
        this(packageVersionId, packageId, packageType, topicId, rulesJson, sections, placementPool, requiredFeatureKey,
                null);
    }

    public PackageVersionContentResult(UUID packageVersionId, UUID packageId, PackageType packageType,
                                       UUID topicId, String rulesJson, List<Section> sections,
                                       PlacementPool placementPool) {
        this(packageVersionId, packageId, packageType, topicId, rulesJson, sections, placementPool, null);
    }

    public PackageVersionContentResult(UUID packageVersionId, UUID packageId, PackageType packageType,
                                       UUID topicId, String rulesJson, List<Section> sections) {
        this(packageVersionId, packageId, packageType, topicId, rulesJson, sections, null, null);
    }

    public PackageVersionContentResult withSections(List<Section> newSections) {
        return new PackageVersionContentResult(packageVersionId, packageId, packageType, topicId, rulesJson,
                newSections, placementPool, requiredFeatureKey, title);
    }

    /** {@code passage}: text of the section's PASSAGE asset, or null; {@code audio}: its AUDIO asset, or null. */
    public record Section(
            UUID sectionId,
            String title,
            Skill skill,
            String instructions,
            int sortOrder,
            Integer partNo,
            Integer timeLimitSeconds,
            String passage,
            SectionAudio audio,
            List<QuestionGroup> groups,
            List<Item> items
    ) {
        public Section(UUID sectionId, String title, Skill skill, String instructions, int sortOrder,
                       String passage, SectionAudio audio, List<Item> items) {
            this(sectionId, title, skill, instructions, sortOrder, null, null, passage, audio, List.of(), items);
        }
        public Section withAudio(SectionAudio newAudio) {
            return new Section(sectionId, title, skill, instructions, sortOrder, partNo, timeLimitSeconds,
                    passage, newAudio, groups, items);
        }

        public Section withItems(List<Item> newItems) {
            return new Section(sectionId, title, skill, instructions, sortOrder, partNo, timeLimitSeconds,
                    passage, audio, groups, newItems);
        }
    }

    public record QuestionGroup(UUID groupId, int sortOrder, String formatCode, String instructions) {}

    /**
     * {@code mediaUrl} is set once the use case has checked the stored reference; it is what a player loads now and, for
     * Premium audio, expires. {@code stableUrl} never expires and is the only one a consumer may keep. The transcript is
     * an answer.
     */
    public record SectionAudio(UUID assetId, String mediaReference, String mediaUrl, Integer durationSeconds,
                               String transcript, AccessTier accessTier, String stableUrl) {
        public SectionAudio(UUID assetId, String mediaReference, String mediaUrl, Integer durationSeconds,
                            String transcript) {
            this(assetId, mediaReference, mediaUrl, durationSeconds, transcript, AccessTier.PUBLIC, null);
        }

        public SectionAudio withUrls(String mediaUrl, String stableUrl) {
            return new SectionAudio(assetId, mediaReference, mediaUrl, durationSeconds, transcript, accessTier,
                    stableUrl);
        }
    }

    /** {@code questionId} is the question all of its versions share; null when the reader did not look it up. */
    public record Item(
            UUID questionVersionId,
            int sortOrder,
            String stem,
            String optionsJson,
            String answerSpecJson,
            String explanation,
            String hint,
            double maxScore,
            UUID groupId,
            List<KnowledgePointMapping> knowledgePointMappings,
            String guide,
            List<Image> images,
            UUID questionId
    ) {
        public Item(UUID questionVersionId, int sortOrder, String stem, String optionsJson, String answerSpecJson,
                    String explanation, String hint, double maxScore, UUID groupId,
                    List<KnowledgePointMapping> knowledgePointMappings, String guide, List<Image> images) {
            this(questionVersionId, sortOrder, stem, optionsJson, answerSpecJson, explanation, hint, maxScore,
                    groupId, knowledgePointMappings, guide, images, null);
        }

        public Item(UUID questionVersionId, int sortOrder, String stem, String optionsJson, String answerSpecJson,
                    String explanation, String hint, double maxScore, UUID groupId,
                    List<KnowledgePointMapping> knowledgePointMappings) {
            this(questionVersionId, sortOrder, stem, optionsJson, answerSpecJson, explanation, hint, maxScore,
                    groupId, knowledgePointMappings, null, List.of());
        }

        public Item(UUID questionVersionId, int sortOrder, String stem, String optionsJson, String answerSpecJson,
                    String explanation, String hint, double maxScore, List<KnowledgePointMapping> knowledgePointMappings) {
            this(questionVersionId, sortOrder, stem, optionsJson, answerSpecJson, explanation, hint, maxScore, null,
                    knowledgePointMappings);
        }

        public Item withImages(List<Image> newImages) {
            return new Item(questionVersionId, sortOrder, stem, optionsJson, answerSpecJson, explanation, hint,
                    maxScore, groupId, knowledgePointMappings, guide, newImages, questionId);
        }
    }

    public record Image(String mediaReference, String mediaUrl, String altText) {}

    public record KnowledgePointMapping(UUID knowledgePointId, double weight) {}
}
