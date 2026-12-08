package com.ieltspath.content.application.usecase;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.ieltspath.content.application.result.PackageVersionContentResult;
import com.ieltspath.content.domain.vo.LessonBlockKind;
import com.ieltspath.content.domain.vo.Skill;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * What a mock test needs before learners can sit it: the four skills in the order of the real exam, one exam clock per
 * skill, and questions each skill can mark. The clock of a skill is the time limit of its first section; any later
 * section of the same skill (another part) shares that clock and sets none of its own.
 */
final class MockTestPublishRules {
    static final List<Skill> EXAM_ORDER = List.of(Skill.LISTENING, Skill.READING, Skill.WRITING, Skill.SPEAKING);
    private static final Map<Skill, String> NAME = Map.of(Skill.LISTENING, "Nghe", Skill.READING, "Đọc",
            Skill.WRITING, "Viết", Skill.SPEAKING, "Nói");
    private static final ObjectMapper JSON = new ObjectMapper();

    private MockTestPublishRules() {}

    /** One message per problem, each naming the part of the test that has it; empty when the test can be published. */
    static List<String> issues(PackageVersionContentResult version) {
        List<String> issues = new ArrayList<>();
        List<PackageVersionContentResult.Section> sections = version.sections();

        for (Skill skill : EXAM_ORDER) {
            if (sections.stream().noneMatch(section -> section.skill() == skill)) {
                issues.add("Đề thi thử thiếu phần " + NAME.get(skill));
            }
        }
        if (sections.stream().anyMatch(section -> section.skill() == null || !EXAM_ORDER.contains(section.skill()))) {
            issues.add("Mỗi phần của đề thi thử phải thuộc một trong bốn kỹ năng Nghe, Đọc, Viết, Nói");
        }
        if (!inExamOrder(sections)) {
            issues.add("Các phần của đề thi thử phải theo đúng thứ tự thi: Nghe, Đọc, Viết, Nói, mỗi kỹ năng liền nhau");
        }

        for (Skill skill : EXAM_ORDER) {
            List<PackageVersionContentResult.Section> parts = sections.stream()
                    .filter(section -> section.skill() == skill).toList();
            if (parts.isEmpty()) continue;
            String name = NAME.get(skill);
            Integer clock = parts.getFirst().timeLimitSeconds();
            if (clock == null || clock <= 0) {
                issues.add("Phần " + name + " cần thời gian làm bài lớn hơn 0 ở phần đầu tiên");
            }
            if (parts.stream().skip(1).anyMatch(part -> part.timeLimitSeconds() != null)) {
                issues.add("Các phần sau của kỹ năng " + name
                        + " dùng chung thời gian với phần đầu, không đặt thời gian riêng");
            }
            if (parts.stream().allMatch(part -> part.items().isEmpty())) {
                issues.add("Phần " + name + " chưa có câu hỏi nào");
            }
            for (PackageVersionContentResult.Section part : parts) {
                issues.addAll(sectionIssues(skill, part));
            }
        }
        return List.copyOf(issues);
    }

    private static List<String> sectionIssues(Skill skill, PackageVersionContentResult.Section part) {
        List<String> issues = new ArrayList<>();
        String label = "Phần " + NAME.get(skill) + " \"" + part.title() + "\"";
        if (skill == Skill.LISTENING && (part.audio() == null || part.audio().assetId() == null)) {
            issues.add(label + " chưa có audio");
        }
        if (skill == Skill.READING && (part.passage() == null || part.passage().isBlank())) {
            issues.add(label + " chưa có bài đọc");
        }
        for (PackageVersionContentResult.Item item : part.items()) {
            String type = specType(item.answerSpecJson());
            boolean valid = switch (skill) {
                case LISTENING, READING -> PublishContentPackageUseCase.autoGradable(item.answerSpecJson());
                case WRITING -> LessonBlockKind.ESSAY_SPEC_TYPE.equals(type);
                case SPEAKING -> "SPEAKING".equals(type);
                default -> false;
            };
            if (!valid) {
                issues.add(label + " có câu " + item.sortOrder() + " không đúng loại câu hỏi của kỹ năng này");
            }
        }
        return issues;
    }

    /** The skills appear in exam order and each skill's sections are next to each other. */
    private static boolean inExamOrder(List<PackageVersionContentResult.Section> sections) {
        int last = -1;
        for (PackageVersionContentResult.Section section : sections) {
            int position = EXAM_ORDER.indexOf(section.skill());
            if (position < 0 || position < last) return false;
            last = position;
        }
        return true;
    }

    private static String specType(String answerSpecJson) {
        if (answerSpecJson == null) return "";
        try {
            JsonNode spec = JSON.readTree(answerSpecJson);
            return spec == null ? "" : spec.path("type").asText("");
        } catch (JsonProcessingException ex) {
            return "";
        }
    }
}
