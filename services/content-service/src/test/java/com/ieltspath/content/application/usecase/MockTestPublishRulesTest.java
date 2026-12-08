package com.ieltspath.content.application.usecase;

import com.ieltspath.content.application.result.PackageVersionContentResult;
import com.ieltspath.content.application.result.PackageVersionContentResult.Item;
import com.ieltspath.content.application.result.PackageVersionContentResult.Section;
import com.ieltspath.content.application.result.PackageVersionContentResult.SectionAudio;
import com.ieltspath.content.domain.vo.PackageType;
import com.ieltspath.content.domain.vo.Skill;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class MockTestPublishRulesTest {
    private static final String CHOICE = "{\"type\":\"CHOICE\",\"correct\":\"A\"}";
    private static final String ESSAY = "{\"type\":\"ESSAY\",\"task\":\"TASK_2\"}";
    private static final String SPEAKING = "{\"type\":\"SPEAKING\",\"part\":1}";

    @Test
    void aCompleteTestInExamOrderHasNoIssue() {
        assertThat(MockTestPublishRules.issues(version(listening(1800), reading(3600), writing(3600), speaking(840))))
                .isEmpty();
    }

    @Test
    void aSkillThatIsMissingIsNamed() {
        assertThat(MockTestPublishRules.issues(version(listening(1800), reading(3600), writing(3600))))
                .containsExactly("Đề thi thử thiếu phần Nói");
        assertThat(MockTestPublishRules.issues(version())).hasSize(4)
                .contains("Đề thi thử thiếu phần Nghe", "Đề thi thử thiếu phần Đọc", "Đề thi thử thiếu phần Viết",
                        "Đề thi thử thiếu phần Nói");
    }

    @Test
    void sectionsOutOfExamOrderAreRefused() {
        assertThat(MockTestPublishRules.issues(version(reading(3600), listening(1800), writing(3600), speaking(840))))
                .anyMatch(issue -> issue.contains("đúng thứ tự thi"));
        assertThat(MockTestPublishRules.issues(version(listening(1800), reading(3600), listening(null), writing(3600),
                speaking(840)))).anyMatch(issue -> issue.contains("đúng thứ tự thi"));
    }

    @Test
    void everySkillNeedsAClockOnItsFirstSectionAndLaterPartsShareIt() {
        assertThat(MockTestPublishRules.issues(version(listening(null), reading(3600), writing(3600), speaking(840))))
                .containsExactly("Phần Nghe cần thời gian làm bài lớn hơn 0 ở phần đầu tiên");
        assertThat(MockTestPublishRules.issues(version(listening(0), reading(3600), writing(3600), speaking(840))))
                .containsExactly("Phần Nghe cần thời gian làm bài lớn hơn 0 ở phần đầu tiên");
        assertThat(MockTestPublishRules.issues(version(listening(1800), listening(600), reading(3600), writing(3600),
                speaking(840)))).containsExactly(
                "Các phần sau của kỹ năng Nghe dùng chung thời gian với phần đầu, không đặt thời gian riêng");
        assertThat(MockTestPublishRules.issues(version(listening(1800), listening(null), reading(3600), writing(3600),
                speaking(840)))).isEmpty();
    }

    @Test
    void listeningNeedsAudioReadingNeedsAPassageAndEverySkillNeedsQuestions() {
        Section noAudio = section(Skill.LISTENING, 1800, null, "passage", List.of(item(CHOICE)));
        Section noPassage = section(Skill.READING, 3600, null, "  ", List.of(item(CHOICE)));
        Section noQuestions = section(Skill.WRITING, 3600, null, null, List.of());

        assertThat(MockTestPublishRules.issues(version(noAudio, noPassage, noQuestions, speaking(840))))
                .anyMatch(issue -> issue.contains("Phần Nghe") && issue.contains("chưa có audio"))
                .anyMatch(issue -> issue.contains("Phần Đọc") && issue.contains("chưa có bài đọc"))
                .contains("Phần Viết chưa có câu hỏi nào");
    }

    @Test
    void questionsMustBeOfAKindTheirSkillCanMark() {
        Section badListening = section(Skill.LISTENING, 1800, audio(), null, List.of(item(ESSAY)));
        Section badWriting = section(Skill.WRITING, 3600, null, null, List.of(item(CHOICE)));
        Section badSpeaking = section(Skill.SPEAKING, 840, null, null, List.of(item(ESSAY)));

        assertThat(MockTestPublishRules.issues(version(badListening, reading(3600), badWriting, badSpeaking)))
                .anyMatch(issue -> issue.contains("Phần Nghe") && issue.contains("không đúng loại câu hỏi"))
                .anyMatch(issue -> issue.contains("Phần Viết") && issue.contains("không đúng loại câu hỏi"))
                .anyMatch(issue -> issue.contains("Phần Nói") && issue.contains("không đúng loại câu hỏi"));
    }

    private static PackageVersionContentResult version(Section... sections) {
        List<Section> ordered = new ArrayList<>();
        for (int i = 0; i < sections.length; i++) {
            Section s = sections[i];
            ordered.add(new Section(s.sectionId(), s.title(), s.skill(), s.instructions(), i + 1, s.partNo(),
                    s.timeLimitSeconds(), s.passage(), s.audio(), s.groups(), s.items()));
        }
        return new PackageVersionContentResult(UUID.randomUUID(), UUID.randomUUID(), PackageType.MOCK_TEST, null, "{}",
                ordered);
    }

    private static Section listening(Integer seconds) {
        return section(Skill.LISTENING, seconds, audio(), null, List.of(item(CHOICE)));
    }

    private static Section reading(Integer seconds) {
        return section(Skill.READING, seconds, null, "A passage.", List.of(item(CHOICE)));
    }

    private static Section writing(Integer seconds) {
        return section(Skill.WRITING, seconds, null, null, List.of(item(ESSAY)));
    }

    private static Section speaking(Integer seconds) {
        return section(Skill.SPEAKING, seconds, null, null, List.of(item(SPEAKING)));
    }

    private static Section section(Skill skill, Integer seconds, SectionAudio audio, String passage, List<Item> items) {
        return new Section(UUID.randomUUID(), skill.name() + " part", skill, null, 0, null, seconds, passage, audio,
                List.of(), items);
    }

    private static SectionAudio audio() {
        return new SectionAudio(UUID.randomUUID(), "audio/key.mp3", null, 600, null);
    }

    private static Item item(String answerSpec) {
        return new Item(UUID.randomUUID(), 1, "Question", null, answerSpec, null, null, 1.0, List.of());
    }
}
