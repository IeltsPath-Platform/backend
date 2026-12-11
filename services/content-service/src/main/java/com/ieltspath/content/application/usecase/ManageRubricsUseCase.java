package com.ieltspath.content.application.usecase;

import com.ieltspath.content.domain.aggregate.Rubric;
import com.ieltspath.content.domain.exception.RubricNotFoundException;
import com.ieltspath.content.domain.repository.RubricRepository;
import com.ieltspath.content.domain.vo.RubricVersionRef;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class ManageRubricsUseCase {
    private final RubricRepository rubrics;

    public ManageRubricsUseCase(RubricRepository rubrics) { this.rubrics = rubrics; }

    public Rubric create(String code, String task, int version, String sourceNote,
                         List<Rubric.Criterion> criteria, List<Rubric.Example> examples) {
        return create(code, task, version, sourceNote, null, criteria, examples);
    }

    public Rubric create(String code, String task, int version, String sourceNote, String systemPrompt,
                         List<Rubric.Criterion> criteria, List<Rubric.Example> examples) {
        return rubrics.create(new Rubric(code, task, version, sourceNote, "DRAFT", systemPrompt, criteria, examples));
    }

    public Rubric updateDraft(String code, int version, String task, String sourceNote,
                              List<Rubric.Criterion> criteria, List<Rubric.Example> examples) {
        return updateDraft(code, version, task, sourceNote, null, criteria, examples);
    }

    public Rubric updateDraft(String code, int version, String task, String sourceNote, String systemPrompt,
                              List<Rubric.Criterion> criteria, List<Rubric.Example> examples) {
        return rubrics.updateDraft(code, version, new Rubric(code, task, version, sourceNote, "DRAFT", systemPrompt,
                criteria, examples));
    }

    public Rubric activate(String code, int version) { return rubrics.activate(code, version); }

    @Transactional(readOnly = true)
    public Rubric authorVersion(String code, int version) {
        return rubrics.findByCodeAndVersion(code, version)
                .orElseThrow(() -> new RubricNotFoundException("Không tìm thấy phiên bản rubric."));
    }

    @Transactional(readOnly = true)
    public List<Rubric> active(String task) { return rubrics.findActive(requireTask(task)); }

    @Transactional(readOnly = true)
    public List<Rubric> drafts(String task) { return rubrics.findDrafts(requireTask(task)); }

    /**
     * Every version of a rubric, including retired ones. Creating a draft needs the highest number ever used, not the
     * highest one still visible, or a new draft could reuse a retired version's number.
     */
    @Transactional(readOnly = true)
    public List<RubricVersionRef> versions(String code) {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("Cần có mã rubric");
        }
        return rubrics.findVersions(code.trim());
    }

    @Transactional(readOnly = true)
    public Rubric byVersion(String code, int version) {
        return rubrics.findByCodeAndVersion(code, version)
                .filter(r -> !"DRAFT".equals(r.status()))
                .orElseThrow(() -> new RubricNotFoundException("Không tìm thấy rubric đã xuất bản: " + code + "@" + version));
    }

    @Transactional(readOnly = true)
    public Rubric activeRubric(String task) {
        return active(task).stream().findFirst()
                .orElseThrow(() -> new RubricNotFoundException("Chưa có rubric đang dùng cho loại bài: " + task));
    }

    private static String requireTask(String task) {
        if (!List.of("TASK_1", "TASK_2", "SPEAKING").contains(task)) {
            throw new IllegalArgumentException("Loại bài phải là TASK_1, TASK_2 hoặc SPEAKING");
        }
        return task;
    }
}
