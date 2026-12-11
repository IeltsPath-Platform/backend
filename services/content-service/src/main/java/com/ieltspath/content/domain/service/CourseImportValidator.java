package com.ieltspath.content.domain.service;

import com.ieltspath.content.domain.vo.BlockType;
import com.ieltspath.content.domain.vo.CourseDraftStructure;
import com.ieltspath.content.domain.vo.CourseDraftStructure.BlockPlan;
import com.ieltspath.content.domain.vo.CourseDraftStructure.CourseInfo;
import com.ieltspath.content.domain.vo.CourseDraftStructure.LessonPlan;
import com.ieltspath.content.domain.vo.CourseDraftStructure.TopicPlan;
import com.ieltspath.content.domain.vo.CourseImportModel;
import com.ieltspath.content.domain.vo.CourseImportModel.Issue;
import com.ieltspath.content.domain.vo.CourseImportModel.Row;
import com.ieltspath.content.domain.vo.CourseImportPlan;
import com.ieltspath.content.domain.vo.CourseImportPlan.Option;
import com.ieltspath.content.domain.vo.CourseImportPlan.PackagePlan;
import com.ieltspath.content.domain.vo.CourseImportPlan.QuestionPlan;
import com.ieltspath.content.domain.vo.ImportCatalogFacts;
import com.ieltspath.content.domain.vo.PackageType;
import com.ieltspath.content.domain.vo.QuestionDifficulty;
import com.ieltspath.content.domain.vo.QuestionType;
import com.ieltspath.content.domain.vo.Skill;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Checks the rows of a course import workbook and, when they hold together, resolves them into an import plan. It
 * covers what the rows can say about themselves and about the codes in the catalogue; the knowledge tree checks (coverage,
 * prerequisite order, practice material) are made afterwards on the plan's structure. Reads no storage and no file.
 */
public class CourseImportValidator {

    public static final Set<QuestionType> SUPPORTED_TYPES = Set.of(QuestionType.MULTIPLE_CHOICE,
            QuestionType.TRUE_FALSE_NOT_GIVEN, QuestionType.FILL_IN_BLANK, QuestionType.SHORT_ANSWER);
    static final int MAX_OPTIONS = 6;
    private static final Pattern CODE = Pattern.compile("[A-Za-z0-9._-]{1,100}");

    /** The outcome: the errors found, and the plan when there are none. */
    public record Validated(List<Issue> errors, CourseImportPlan plan, Summary summary) {
    }

    public record Summary(int topics, int lessons, int questions, int packages) {
    }

    private final List<Issue> errors = new ArrayList<>();

    private CourseImportValidator() {
    }

    /** One check collects the problems of its own run; nothing is kept between calls. */
    public static Validated validate(CourseImportModel model, ImportCatalogFacts facts) {
        return new CourseImportValidator().run(model, facts);
    }

    private Validated run(CourseImportModel model, ImportCatalogFacts facts) {
        CourseInfo course = course(model, facts);
        Map<String, Row> topicRows = new LinkedHashMap<>();
        Set<String> declaredTopicCodes = declaredValues(model, CourseImportModel.TOPICS, "code");
        Set<String> declaredQuestionRefs = declaredValues(model, CourseImportModel.QUESTIONS, "importRef");
        List<TopicDraft> topics = topics(model, topicRows, facts);
        Map<String, Row> lessonRows = new LinkedHashMap<>();
        Map<String, QuestionPlan> questions = questions(model, facts);
        List<LessonDraft> lessons = lessons(model, topicRows.keySet(), declaredTopicCodes, lessonRows, facts);
        attachBlocks(model, lessons, lessonRows, questions, declaredQuestionRefs, facts);
        List<PackagePlan> packages = packages(model, topicRows.keySet(), lessonRows.keySet(), questions, declaredQuestionRefs, facts);

        Summary summary = new Summary(topics.size(), lessons.size(), questions.size(), packages.size());
        if (!errors.isEmpty()) {
            return new Validated(List.copyOf(errors), null, summary);
        }
        List<TopicPlan> plannedTopics = new ArrayList<>();
        for (TopicDraft topic : topics) {
            List<LessonPlan> plannedLessons = lessons.stream().filter(l -> l.topicCode.equals(topic.code))
                    .sorted(Comparator.comparingInt((LessonDraft l) -> l.order).thenComparingInt(l -> l.row))
                    .map(LessonDraft::plan).toList();
            plannedTopics.add(new TopicPlan(topic.code, topic.name, topic.skill, topic.sortOrder, plannedLessons, null));
        }
        CourseDraftStructure structure = new CourseDraftStructure(course, plannedTopics, null, List.of(), List.of());
        return new Validated(List.of(), new CourseImportPlan(structure, List.copyOf(questions.values()), packages,
                facts.knowledgePointIdsByCode()), summary);
    }

    // --- Course

    private CourseInfo course(CourseImportModel model, ImportCatalogFacts facts) {
        List<Row> rows = model.rows(CourseImportModel.COURSE);
        if (rows.size() != 1) {
            add(CourseImportModel.COURSE, rows.isEmpty() ? 0 : rows.get(1).number(), "", rows.isEmpty() ? "REQUIRED"
                    : "DUPLICATE", rows.isEmpty() ? "Trang Course cần có một dòng dữ liệu." : "Trang Course chỉ được có một dòng dữ liệu.");
            return null;
        }
        Row row = rows.get(0);
        String code = code(CourseImportModel.COURSE, row, "code");
        String name = text(CourseImportModel.COURSE, row, "name", 255);
        BigDecimal band = band(CourseImportModel.COURSE, row, "bandLevel");
        if (code != null && facts.takenCourseCodes().contains(code)) {
            add(CourseImportModel.COURSE, row.number(), "code", "CODE_CONFLICT", "Mã khóa học đã tồn tại. Vui lòng chọn mã khác.");
        }
        if (band != null && facts.takenBandLevels().contains(band.stripTrailingZeros().toPlainString())) {
            add(CourseImportModel.COURSE, row.number(), "bandLevel", "CODE_CONFLICT", "Đã có khóa học ở band này. Vui lòng chọn band khác.");
        }
        return code == null || name == null || band == null ? null : new CourseInfo(code, name, band);
    }

    // --- Topics

    private record TopicDraft(String code, String name, Skill skill, int sortOrder) {
    }

    private List<TopicDraft> topics(CourseImportModel model, Map<String, Row> rowsByCode, ImportCatalogFacts facts) {
        List<TopicDraft> topics = new ArrayList<>();
        Set<Integer> sortOrders = new HashSet<>();
        List<Row> rows = model.rows(CourseImportModel.TOPICS);
        if (rows.isEmpty()) add(CourseImportModel.TOPICS, 0, "", "REQUIRED", "Trang Topics cần có ít nhất một dòng dữ liệu.");
        for (Row row : rows) {
            String code = code(CourseImportModel.TOPICS, row, "code");
            String name = text(CourseImportModel.TOPICS, row, "name", 255);
            Skill skill = enumValue(CourseImportModel.TOPICS, row, "skill", Skill.class);
            Integer sortOrder = integer(CourseImportModel.TOPICS, row, "sortOrder", true);
            if (code != null) {
                if (rowsByCode.put(code, row) != null) {
                    add(CourseImportModel.TOPICS, row.number(), "code", "DUPLICATE", "Mã chủ đề bị lặp trong tệp. Vui lòng dùng mã riêng cho mỗi chủ đề.");
                } else if (facts.takenTopicCodes().contains(code)) {
                    add(CourseImportModel.TOPICS, row.number(), "code", "CODE_CONFLICT", "Mã chủ đề đã tồn tại. Vui lòng chọn mã khác.");
                }
            }
            if (sortOrder != null) {
                if (!sortOrders.add(sortOrder)) {
                    add(CourseImportModel.TOPICS, row.number(), "sortOrder", "DUPLICATE", "Thứ tự bị lặp trong tệp. Vui lòng chọn thứ tự khác.");
                } else if (facts.takenTopicSortOrders().contains(sortOrder)) {
                    add(CourseImportModel.TOPICS, row.number(), "sortOrder", "CODE_CONFLICT", "Đã có chủ đề ở thứ tự này. Vui lòng chọn thứ tự khác.");
                }
            }
            if (code != null && name != null && skill != null && sortOrder != null) {
                topics.add(new TopicDraft(code, name, skill, sortOrder));
            }
        }
        return topics;
    }

    // --- Lessons and blocks

    private static final class LessonDraft {
        final String code;
        final String topicCode;
        final String title;
        final String summary;
        final int order;
        final int row;
        final List<UUID> knowledgePoints;
        final List<BlockDraft> blocks = new ArrayList<>();

        LessonDraft(String code, String topicCode, String title, String summary, int order, int row,
                    List<UUID> knowledgePoints) {
            this.code = code;
            this.topicCode = topicCode;
            this.title = title;
            this.summary = summary;
            this.order = order;
            this.row = row;
            this.knowledgePoints = knowledgePoints;
        }

        LessonPlan plan() {
            List<BlockPlan> planned = blocks.stream()
                    .sorted(Comparator.comparingInt((BlockDraft b) -> b.order).thenComparingInt(b -> b.row))
                    .map(b -> b.plan).toList();
            return new LessonPlan(code, title, summary, knowledgePoints, planned, List.of());
        }
    }

    private record BlockDraft(int order, int row, BlockPlan plan) {
    }

    private List<LessonDraft> lessons(CourseImportModel model, Set<String> topicCodes, Set<String> declaredTopicCodes,
                                      Map<String, Row> rowsByCode, ImportCatalogFacts facts) {
        List<LessonDraft> lessons = new ArrayList<>();
        List<Row> rows = model.rows(CourseImportModel.LESSONS);
        if (rows.isEmpty()) add(CourseImportModel.LESSONS, 0, "", "REQUIRED", "Trang Lessons cần có ít nhất một dòng dữ liệu.");
        for (Row row : rows) {
            String code = code(CourseImportModel.LESSONS, row, "code");
            String topicCode = row.get("topicCode");
            String title = text(CourseImportModel.LESSONS, row, "title", 255);
            if (topicCode.isEmpty()) {
                add(CourseImportModel.LESSONS, row.number(), "topicCode", "REQUIRED", "Vui lòng nhập mã chủ đề của bài học.");
            } else if (!declaredTopicCodes.contains(topicCode)) {
                add(CourseImportModel.LESSONS, row.number(), "topicCode", "UNKNOWN_REFERENCE",
                        "Mã chủ đề không có trong trang Topics. Vui lòng kiểm tra lại.");
            }
            String summary = row.get("summary");
            if (summary.length() > 2000) add(CourseImportModel.LESSONS, row.number(), "summary", "TOO_LONG",
                    "Tóm tắt không được dài quá 2000 ký tự.");
            Integer order = integer(CourseImportModel.LESSONS, row, "sortOrder", false);
            List<UUID> points = knowledgePoints(CourseImportModel.LESSONS, row, facts);
            if (code != null) {
                if (rowsByCode.put(code, row) != null) {
                    add(CourseImportModel.LESSONS, row.number(), "code", "DUPLICATE", "Mã bài học bị lặp trong tệp. Vui lòng dùng mã riêng cho mỗi bài học.");
                } else if (facts.takenLessonCodes().contains(code)) {
                    add(CourseImportModel.LESSONS, row.number(), "code", "CODE_CONFLICT", "Mã bài học đã tồn tại. Vui lòng chọn mã khác.");
                }
            }
            if (code != null && title != null && topicCodes.contains(topicCode)) {
                lessons.add(new LessonDraft(code, topicCode, title, summary.isEmpty() ? null : summary,
                        order == null ? row.number() : order, row.number(), points));
            }
        }
        return lessons;
    }

    private void attachBlocks(CourseImportModel model, List<LessonDraft> lessons, Map<String, Row> lessonRows,
                              Map<String, QuestionPlan> questions, Set<String> declaredQuestionRefs,
                              ImportCatalogFacts facts) {
        Map<String, LessonDraft> byCode = new HashMap<>();
        lessons.forEach(lesson -> byCode.put(lesson.code, lesson));
        for (Row row : model.rows(CourseImportModel.BLOCKS)) {
            String lessonCode = row.get("lessonCode");
            if (!lessonRows.containsKey(lessonCode)) {
                add(CourseImportModel.BLOCKS, row.number(), "lessonCode", lessonCode.isEmpty() ? "REQUIRED"
                        : "UNKNOWN_REFERENCE", "Mã bài học không có trong trang Lessons. Vui lòng kiểm tra lại.");
                continue;
            }
            Integer order = integer(CourseImportModel.BLOCKS, row, "sortOrder", false);
            BlockType type = blockType(row);
            if (type == null) continue;
            BlockPlan plan;
            if (type == BlockType.TEXT) {
                if (!row.get("questionRefs").isEmpty()) {
                    add(CourseImportModel.BLOCKS, row.number(), "questionRefs", "INVALID_VALUE",
                            "Khối văn bản không được chứa câu hỏi.");
                }
                if (row.get("text").length() > 20000) {
                    add(CourseImportModel.BLOCKS, row.number(), "text", "TOO_LONG", "Nội dung văn bản quá dài. Vui lòng rút ngắn.");
                }
                plan = new BlockPlan(BlockType.TEXT, row.get("text"), knowledgePoints(CourseImportModel.BLOCKS, row,
                        facts), List.of());
            } else {
                if (!row.get("knowledgePointCodes").isEmpty()) {
                    add(CourseImportModel.BLOCKS, row.number(), "knowledgePointCodes", "INVALID_VALUE",
                            "Khối bài tập lấy điểm kiến thức từ câu hỏi. Vui lòng bỏ danh sách điểm kiến thức nhập riêng.");
                }
                if (!row.get("text").isEmpty()) {
                    add(CourseImportModel.BLOCKS, row.number(), "text", "INVALID_VALUE", "Khối bài tập không được chứa văn bản nhập riêng.");
                }
                plan = new BlockPlan(BlockType.EXERCISE, null, List.of(),
                        questionRefs(CourseImportModel.BLOCKS, row, questions, declaredQuestionRefs, facts, true));
            }
            LessonDraft lesson = byCode.get(lessonCode);
            if (lesson != null) {
                lesson.blocks.add(new BlockDraft(order == null ? row.number() : order, row.number(), plan));
            }
        }
    }

    private BlockType blockType(Row row) {
        String value = row.get("type");
        if (value.equals("TEXT")) return BlockType.TEXT;
        if (value.equals("EXERCISE")) return BlockType.EXERCISE;
        add(CourseImportModel.BLOCKS, row.number(), "type", value.isEmpty() ? "REQUIRED" : "INVALID_VALUE",
                "Loại khối phải là TEXT (văn bản) hoặc EXERCISE (bài tập).");
        return null;
    }

    // --- Questions

    private Map<String, QuestionPlan> questions(CourseImportModel model, ImportCatalogFacts facts) {
        Map<String, QuestionPlan> plans = new LinkedHashMap<>();
        Set<String> seen = new HashSet<>();
        for (Row row : model.rows(CourseImportModel.QUESTIONS)) {
            String sheet = CourseImportModel.QUESTIONS;
            int before = errors.size();
            String importRef = code(sheet, row, "importRef");
            if (importRef != null) {
                if (!seen.add(importRef)) {
                    add(sheet, row.number(), "importRef", "DUPLICATE", "Mã tham chiếu câu hỏi bị lặp trong tệp. Vui lòng chọn mã khác.");
                } else if (facts.existingImportRefs().contains(importRef)) {
                    add(sheet, row.number(), "importRef", "CODE_CONFLICT", "Mã tham chiếu đã thuộc một câu hỏi khác. Vui lòng chọn mã khác.");
                }
            }
            QuestionType type = questionType(row);
            Skill skill = enumValue(sheet, row, "skill", Skill.class);
            String stem = text(sheet, row, "stem", 4000);
            String explanation = row.get("explanation");
            if (explanation.isEmpty()) {
                add(sheet, row.number(), "explanation", "NO_EXPLANATION", "Mỗi câu hỏi cần có lời giải thích.");
            } else if (explanation.length() > 4000) {
                add(sheet, row.number(), "explanation", "TOO_LONG", "Lời giải thích quá dài. Vui lòng rút ngắn.");
            }
            QuestionDifficulty difficulty = difficulty(row);
            List<UUID> points = knowledgePoints(sheet, row, facts);
            if (points.isEmpty() && row.get("knowledgePointCodes").isEmpty()) {
                add(sheet, row.number(), "knowledgePointCodes", "REQUIRED", "Mỗi câu hỏi cần có ít nhất một điểm kiến thức.");
            }

            List<Option> options = new ArrayList<>();
            String correct = "";
            List<String> accepted = new ArrayList<>();
            Map<String, String> distractors = new LinkedHashMap<>();
            if (type == QuestionType.TRUE_FALSE_NOT_GIVEN) {
                options.add(new Option("TRUE", "True"));
                options.add(new Option("FALSE", "False"));
                options.add(new Option("NOT_GIVEN", "Not Given"));
                correct = row.get("answer").toUpperCase(java.util.Locale.ROOT);
                String answer = correct;
                if (options.stream().noneMatch(option -> option.key().equals(answer))) {
                    add(sheet, row.number(), "answer", "ANSWER_NOT_IN_OPTIONS",
                            "Đáp án phải là TRUE, FALSE hoặc NOT_GIVEN.");
                }
                distractors(sheet, row, options, correct, facts, distractors);
            } else if (type == QuestionType.MULTIPLE_CHOICE) {
                for (char key = 'A'; key < 'A' + MAX_OPTIONS; key++) {
                    String content = row.get("option" + key);
                    if (!content.isEmpty()) options.add(new Option(String.valueOf(key), content));
                }
                correct = row.get("answer").toUpperCase(java.util.Locale.ROOT);
                String answer = correct;
                if (options.size() < 2) {
                    add(sheet, row.number(), "optionA", "NOT_ENOUGH_OPTIONS", "Câu trắc nghiệm cần có ít nhất hai lựa chọn.");
                } else if (options.stream().noneMatch(option -> option.key().equals(answer))) {
                    add(sheet, row.number(), "answer", "ANSWER_NOT_IN_OPTIONS", "Đáp án không thuộc các lựa chọn. Vui lòng kiểm tra lại.");
                }
                distractors(sheet, row, options, correct, facts, distractors);
            } else if (type != null) {
                for (String value : row.get("answer").split("\\|")) {
                    if (!value.isBlank()) accepted.add(value.strip());
                }
                if (accepted.isEmpty()) {
                    add(sheet, row.number(), "answer", "NO_ACCEPTED_ANSWER", "Vui lòng nhập ít nhất một đáp án được chấp nhận.");
                }
                if (!row.get("distractorErrorCodes").isEmpty()) {
                    add(sheet, row.number(), "distractorErrorCodes", "INVALID_VALUE",
                            "Chỉ câu trắc nghiệm mới được gắn mã lỗi cho lựa chọn sai.");
                }
            }
            if (errors.size() == before && importRef != null && type != null && skill != null && stem != null
                    && difficulty != null) {
                plans.put(importRef, new QuestionPlan(importRef, type, skill, stem, options, correct, accepted, distractors,
                        explanation, difficulty, points, row.number()));
            }
        }
        return plans;
    }

    private QuestionType questionType(Row row) {
        String value = row.get("type");
        if (value.isEmpty()) {
            add(CourseImportModel.QUESTIONS, row.number(), "type", "REQUIRED", "Vui lòng chọn loại câu hỏi.");
            return null;
        }
        try {
            QuestionType type = QuestionType.valueOf(value);
            if (SUPPORTED_TYPES.contains(type)) return type;
        } catch (IllegalArgumentException unknown) {
            // reported below
        }
        add(CourseImportModel.QUESTIONS, row.number(), "type", "UNSUPPORTED_TYPE",
                "Loại câu hỏi phải là MULTIPLE_CHOICE, TRUE_FALSE_NOT_GIVEN, FILL_IN_BLANK hoặc SHORT_ANSWER.");
        return null;
    }

    private QuestionDifficulty difficulty(Row row) {
        String value = row.get("difficulty");
        if (value.isEmpty()) {
            add(CourseImportModel.QUESTIONS, row.number(), "difficulty", "DIFFICULTY_REQUIRED",
                    "Mỗi câu hỏi cần có độ khó.");
            return null;
        }
        try {
            return QuestionDifficulty.valueOf(value);
        } catch (IllegalArgumentException unknown) {
            add(CourseImportModel.QUESTIONS, row.number(), "difficulty", "INVALID_VALUE", "Độ khó phải là EASY (dễ), MEDIUM (vừa) hoặc HARD (khó).");
            return null;
        }
    }

    private static boolean isChoice(QuestionType type) {
        return type == QuestionType.MULTIPLE_CHOICE || type == QuestionType.TRUE_FALSE_NOT_GIVEN;
    }

    /** {@code B=ERROR_CODE;C=ERROR_CODE}: each key is a wrong option, each code an active error type. */
    private void distractors(String sheet, Row row, List<Option> options, String correct, ImportCatalogFacts facts,
                             Map<String, String> into) {
        String text = row.get("distractorErrorCodes");
        if (text.isEmpty()) return;
        Set<String> keys = new HashSet<>();
        options.forEach(option -> keys.add(option.key()));
        for (String pair : text.split("[;,]")) {
            if (pair.isBlank()) continue;
            String[] parts = pair.split("=", 2);
            String key = parts[0].strip().toUpperCase(java.util.Locale.ROOT);
            String code = parts.length == 2 ? parts[1].strip() : "";
            if (!keys.contains(key) || key.equals(correct) || code.isEmpty() || into.containsKey(key)) {
                add(sheet, row.number(), "distractorErrorCodes", "INVALID_VALUE",
                        "Vui lòng dùng dạng B=ERROR_CODE;C=ERROR_CODE và chỉ gắn mỗi lựa chọn sai một lần.");
            } else if (!facts.activeErrorCodes().contains(code)) {
                add(sheet, row.number(), "distractorErrorCodes", "UNKNOWN_ERROR_CODE", "Mã lỗi chưa được kích hoạt. Vui lòng chọn mã lỗi đang hoạt động.");
            } else {
                into.put(key, code);
            }
        }
    }

    // --- Packages

    private List<PackagePlan> packages(CourseImportModel model, Set<String> topicCodes, Set<String> lessonCodes,
                                       Map<String, QuestionPlan> questions, Set<String> declaredQuestionRefs,
                                       ImportCatalogFacts facts) {
        List<PackagePlan> packages = new ArrayList<>();
        Set<String> codes = new HashSet<>();
        for (Row row : model.rows(CourseImportModel.PRACTICE_SETS)) {
            String sheet = CourseImportModel.PRACTICE_SETS;
            String code = packageCode(sheet, row, codes, facts);
            String title = text(sheet, row, "title", 255);
            String lessonCode = row.get("lessonCode");
            if (!lessonCodes.contains(lessonCode)) {
                add(sheet, row.number(), "lessonCode", lessonCode.isEmpty() ? "REQUIRED" : "UNKNOWN_REFERENCE",
                        "Mã bài học không có trong trang Lessons. Vui lòng kiểm tra lại.");
            }
            knowledgePoints(sheet, row, facts);
            List<String> refs = questionRefs(sheet, row, questions, declaredQuestionRefs, facts, true);
            rejectMixedSkills(sheet, row, refs, questions, facts);
            if (code != null && title != null && lessonCodes.contains(lessonCode)) {
                packages.add(new PackagePlan(PackageType.PRACTICE_SET, code, title, lessonCode, null, null, refs,
                        row.number()));
            }
        }
        boolean courseTest = false;
        for (Row row : model.rows(CourseImportModel.TESTS)) {
            String sheet = CourseImportModel.TESTS;
            String kind = row.get("kind");
            String code = packageCode(sheet, row, codes, facts);
            String title = text(sheet, row, "title", 255);
            List<String> refs = questionRefs(sheet, row, questions, declaredQuestionRefs, facts, true);
            String topicCode = row.get("topicCode");
            Integer after = null;
            PackageType type = null;
            boolean placed = false;
            switch (kind) {
                case "TOPIC_TEST" -> {
                    type = PackageType.TOPIC_TEST;
                    placed = topicCodes.contains(topicCode);
                    if (!placed) {
                        add(sheet, row.number(), "topicCode", topicCode.isEmpty() ? "REQUIRED" : "UNKNOWN_REFERENCE",
                                "Bài kiểm tra chủ đề cần dùng mã chủ đề có trong trang Topics.");
                    }
                }
                case "COURSE_TEST" -> {
                    type = PackageType.COURSE_TEST;
                    placed = topicCode.isEmpty() && !courseTest;
                    if (!topicCode.isEmpty()) {
                        add(sheet, row.number(), "topicCode", "INVALID_VALUE", "Bài kiểm tra cuối khóa không gắn chủ đề. Vui lòng để trống mã chủ đề.");
                    }
                    if (courseTest) add(sheet, row.number(), "kind", "DUPLICATE", "Mỗi khóa học chỉ được có một bài kiểm tra cuối khóa.");
                    courseTest = true;
                }
                case "PRACTICE_TEST_MILESTONE" -> {
                    type = PackageType.PRACTICE_TEST;
                    after = integer(sheet, row, "afterTopicSequence", true);
                    placed = after != null && after >= 1 && after <= Math.max(1, topicCodes.size());
                    if (after != null && !placed) {
                        add(sheet, row.number(), "afterTopicSequence", "INVALID_VALUE",
                                "Vị trí phải từ 1 đến tổng số chủ đề.");
                    }
                }
                default -> add(sheet, row.number(), "kind", kind.isEmpty() ? "REQUIRED" : "INVALID_VALUE",
                        "Loại bài kiểm tra phải là TOPIC_TEST, COURSE_TEST hoặc PRACTICE_TEST_MILESTONE.");
            }
            if (code != null && title != null && type != null && placed) {
                packages.add(new PackagePlan(type, code, title, null, type == PackageType.TOPIC_TEST ? topicCode : null,
                        after, refs, row.number()));
            }
        }
        return packages;
    }

    private void rejectMixedSkills(String sheet, Row row, List<String> refs, Map<String, QuestionPlan> questions,
                                  ImportCatalogFacts facts) {
        Set<String> skills = new HashSet<>();
        for (String ref : refs) {
            QuestionPlan question = questions.get(ref);
            if (question != null) skills.add(question.skill().name());
            else {
                String existing = facts.existingQuestionSkillsByRef().get(ref);
                if (existing != null) skills.add(existing);
            }
        }
        if (skills.size() > 1) {
            add(sheet, row.number(), "questionRefs", "MIXED_SKILLS",
                    "Mọi câu hỏi trong cùng một gói phải thuộc cùng một kỹ năng.");
        }
    }

    private static Set<String> declaredValues(CourseImportModel model, String sheet, String column) {
        Set<String> values = new HashSet<>();
        for (Row row : model.rows(sheet)) {
            String value = row.get(column);
            if (!value.isBlank()) values.add(value);
        }
        return values;
    }

    private String packageCode(String sheet, Row row, Set<String> seen, ImportCatalogFacts facts) {
        String code = code(sheet, row, "packageCode");
        if (code == null) return null;
        if (!seen.add(code)) {
            add(sheet, row.number(), "packageCode", "DUPLICATE", "Mã gói bị lặp trong tệp. Vui lòng chọn mã khác.");
        } else if (facts.takenPackageCodes().contains(code)) {
            add(sheet, row.number(), "packageCode", "CODE_CONFLICT", "Mã gói đã tồn tại. Vui lòng chọn mã khác.");
        }
        return code;
    }

    // --- Shared cell rules

    private List<String> questionRefs(String sheet, Row row, Map<String, QuestionPlan> inFile,
                                      Set<String> declaredQuestionRefs, ImportCatalogFacts facts, boolean required) {
        List<String> refs = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String ref : split(row.get("questionRefs"))) {
            if (!seen.add(ref)) {
                add(sheet, row.number(), "questionRefs", "DUPLICATE", "Một câu hỏi bị lặp trong dòng này. Vui lòng bỏ mục trùng.");
            } else if (!inFile.containsKey(ref) && !declaredQuestionRefs.contains(ref)
                    && !facts.existingImportRefs().contains(ref)) {
                add(sheet, row.number(), "questionRefs", "UNKNOWN_QUESTION_REF",
                        "Không tìm thấy câu hỏi trong trang Questions hoặc theo mã tham chiếu đã lưu. Vui lòng kiểm tra mã câu hỏi.");
            } else {
                refs.add(ref);
            }
        }
        if (required && refs.isEmpty() && row.get("questionRefs").isEmpty()) {
            add(sheet, row.number(), "questionRefs", "REQUIRED", "Vui lòng nhập ít nhất một câu hỏi.");
        }
        return refs;
    }

    private List<UUID> knowledgePoints(String sheet, Row row, ImportCatalogFacts facts) {
        List<UUID> ids = new ArrayList<>();
        for (String code : split(row.get("knowledgePointCodes"))) {
            UUID id = facts.knowledgePointIdsByCode().get(code);
            if (id == null) {
                add(sheet, row.number(), "knowledgePointCodes", "UNKNOWN_KNOWLEDGE_POINT",
                        "Mã điểm kiến thức chưa được kích hoạt hoặc không tồn tại. Vui lòng kiểm tra lại.");
            } else if (!ids.contains(id)) {
                ids.add(id);
            }
        }
        return ids;
    }

    private String code(String sheet, Row row, String column) {
        String value = row.get(column);
        if (value.isEmpty()) {
            add(sheet, row.number(), column, "REQUIRED", "Ô này không được để trống.");
            return null;
        }
        if (!CODE.matcher(value).matches()) {
            add(sheet, row.number(), column, "INVALID_VALUE", "Mã chỉ được gồm chữ, số, dấu chấm, gạch dưới và gạch ngang, tối đa 100 ký tự.");
            return null;
        }
        return value;
    }

    private String text(String sheet, Row row, String column, int max) {
        String value = row.get(column);
        if (value.isEmpty()) {
            add(sheet, row.number(), column, "REQUIRED", "Ô này không được để trống.");
            return null;
        }
        if (value.length() > max) {
            add(sheet, row.number(), column, "TOO_LONG", "Nội dung không được dài quá " + max + " ký tự.");
            return null;
        }
        return value;
    }

    private BigDecimal band(String sheet, Row row, String column) {
        String value = row.get(column);
        if (value.isEmpty()) {
            add(sheet, row.number(), column, "REQUIRED", "Ô này không được để trống.");
            return null;
        }
        try {
            BigDecimal band = new BigDecimal(value);
            if (band.signum() >= 0 && band.compareTo(new BigDecimal("9")) <= 0
                    && band.multiply(BigDecimal.valueOf(2)).stripTrailingZeros().scale() <= 0) {
                return band;
            }
        } catch (NumberFormatException notANumber) {
            // reported below
        }
        add(sheet, row.number(), column, "INVALID_VALUE", "Band phải từ 0 đến 9, theo bước 0,5.");
        return null;
    }

    private Integer integer(String sheet, Row row, String column, boolean required) {
        String value = row.get(column);
        if (value.isEmpty()) {
            if (required) add(sheet, row.number(), column, "REQUIRED", "Ô này không được để trống.");
            return null;
        }
        try {
            int number = Integer.parseInt(value);
            if (number >= 0 && number <= 1_000_000) return number;
        } catch (NumberFormatException notANumber) {
            // reported below
        }
        add(sheet, row.number(), column, "INVALID_VALUE", "Vui lòng nhập số nguyên từ 0 đến 1000000.");
        return null;
    }

    private <E extends Enum<E>> E enumValue(String sheet, Row row, String column, Class<E> type) {
        String value = row.get(column);
        if (value.isEmpty()) {
            add(sheet, row.number(), column, "REQUIRED", "Ô này không được để trống.");
            return null;
        }
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException unknown) {
            add(sheet, row.number(), column, "INVALID_VALUE", "Giá trị này không được mẫu nhập cho phép. Vui lòng chọn giá trị hợp lệ.");
            return null;
        }
    }

    private static List<String> split(String text) {
        List<String> parts = new ArrayList<>();
        for (String part : text.split("[,;]")) {
            if (!part.isBlank()) parts.add(part.strip());
        }
        return parts;
    }

    private void add(String sheet, int row, String column, String code, String message) {
        errors.add(new Issue(sheet, row, column, code, message));
    }
}
