package com.ieltspath.content.application.service;

import com.ieltspath.content.application.command.QuestionDraftRequest;
import com.ieltspath.content.domain.aggregate.KnowledgePoint;
import com.ieltspath.content.domain.vo.CefrLevel;
import com.ieltspath.content.domain.vo.QuestionDifficulty;
import com.ieltspath.content.domain.vo.QuestionType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class QuestionDraftPromptBuilderTest {

    @Test
    void describesTheLearnerThePointIsFor() {
        KnowledgePoint point = point("Quá khứ đơn", "Chia động từ ở quá khứ.");
        when(point.getCefrLevel()).thenReturn(CefrLevel.A2);
        when(point.getCanDo()).thenReturn("Kể ba việc đã làm\n  hôm qua.");
        when(point.getScopeIn()).thenReturn("Động từ thường gặp");
        when(point.getScopeOut()).thenReturn("Quá khứ hoàn thành");

        String prompt = build(point, List.of(point("Câu hỏi và phủ định", "Dùng do/does/did."), point("Đại từ", null)));

        assertThat(prompt).contains("""
                Chỉ kiểm tra kiến thức được mô tả dưới đây. Từ vựng và cấu trúc khác trong câu không được vượt quá trình độ đã ghi.

                Kiến thức: Quá khứ đơn
                Mô tả: Chia động từ ở quá khứ.
                Trình độ CEFR: A2
                Người học cần làm được: Kể ba việc đã làm hôm qua.
                Trong phạm vi: Động từ thường gặp
                Ngoài phạm vi, không hỏi: Quá khứ hoàn thành
                Người học đã học trước (được dùng trong câu, không viết câu chỉ kiểm tra riêng phần này):
                - Câu hỏi và phủ định: Dùng do/does/did.
                - Đại từ
                Dạng câu: MULTIPLE_CHOICE
                Số câu: 5
                Độ khó: MEDIUM (so với trình độ trên)
                """);
    }

    @Test
    void leavesOutWhatThePointDoesNotSay() {
        KnowledgePoint point = point("Quá khứ đơn", "Chia động từ ở quá khứ.");
        when(point.getCanDo()).thenReturn("  ");

        assertThat(build(point, List.of())).contains("""
                Chỉ kiểm tra kiến thức được mô tả dưới đây.

                Kiến thức: Quá khứ đơn
                Mô tả: Chia động từ ở quá khứ.
                Dạng câu: MULTIPLE_CHOICE
                Số câu: 5
                Độ khó: MEDIUM
                """);
    }

    private static String build(KnowledgePoint point, List<KnowledgePoint> learnedBefore) {
        return QuestionDraftPromptBuilder.build(point, learnedBefore, new QuestionDraftRequest(UUID.randomUUID(),
                QuestionType.MULTIPLE_CHOICE, 5, QuestionDifficulty.MEDIUM, null), List.of(), List.of());
    }

    private static KnowledgePoint point(String name, String description) {
        KnowledgePoint point = mock(KnowledgePoint.class);
        when(point.getName()).thenReturn(name);
        when(point.getDescription()).thenReturn(description);
        return point;
    }
}
