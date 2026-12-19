-- Learners read these names on the review page, the basket, the knowledge tree and the course path, next to names that
-- are already Vietnamese. Codes and ids stay the same, so evidence, prerequisites and question links are untouched.
-- Descriptions stay as they are: they are grading and drafting prompt text, not screen text.
UPDATE knowledge_points AS point
SET name = renamed.name, updated_at = CURRENT_TIMESTAMP
FROM (VALUES
    ('DEMO_READING_MAIN_IDEA', 'Xác định ý chính'),
    ('R55_READ_SHORT_TEXTS', 'Đọc văn bản ngắn, nắm chủ đề chính'),
    ('R65_EVIDENCE_INFERENCE', 'Suy luận có căn cứ trong bài'),
    ('R65_PARAPHRASE', 'Diễn đạt lại mà giữ nguyên nghĩa'),
    ('L55_FAMILIAR_DETAILS', 'Nghe chi tiết trong bài nói ngắn quen thuộc'),
    ('L55_LETTERS_AND_NAMES', 'Nghe chữ cái và tên được đánh vần'),
    ('G55_ARTICLES', 'Mạo từ và danh từ đếm được'),
    ('G55_BASIC_SENTENCE_PATTERNS', 'Mẫu câu cơ bản'),
    ('G55_COMPARISON', 'Cấu trúc so sánh'),
    ('G55_COMPLEX_SENTENCES', 'Câu phức'),
    ('G55_LINKING_WORDS', 'Từ nối'),
    ('G55_PASSIVE_VOICE', 'Câu bị động'),
    ('G55_RELATIVE_CLAUSES', 'Mệnh đề quan hệ'),
    ('G55_SUBJECT_VERB_AGREEMENT', 'Hòa hợp chủ ngữ và động từ'),
    ('G60_PERFECT_TENSES', 'Các thì hoàn thành'),
    ('V55_ACADEMIC_COLLOCATIONS', 'Cụm từ học thuật thường đi cùng nhau'),
    ('V55_BASIC_WORDS', 'Từ vựng thông dụng hằng ngày'),
    ('V55_COMMON_TOPICS', 'Từ vựng các chủ đề IELTS thường gặp'),
    ('V55_PARAPHRASE_WORDS', 'Từ đồng nghĩa để diễn đạt lại'),
    ('V55_WORD_FORMS', 'Dạng của từ'),
    ('W55_SIMPLE_PARAGRAPH', 'Viết đoạn văn đơn giản'),
    ('S55_PART1_FAMILIAR_ANSWERS', 'Trả lời câu hỏi quen thuộc (Part 1)'),
    ('S55_PRONUNCIATION_BASICS', 'Phát âm cơ bản'),
    ('S60_FLUENCY_COHERENCE', 'Nói trôi chảy và mạch lạc'),
    ('S60_PART2_LONG_TURN', 'Bài nói dài theo thẻ gợi ý (Part 2)'),
    ('S60_SPEAKING_VOCABULARY', 'Từ vựng theo chủ đề và diễn đạt lại khi nói'),
    ('S65_GRAMMAR_RANGE', 'Dùng đa dạng ngữ pháp khi nói'),
    ('S65_PART3_DISCUSSION', 'Thảo luận chủ đề trừu tượng (Part 3)'),
    ('S70_PRONUNCIATION_FEATURES', 'Ngữ điệu và nối âm'),
    ('DEMO_SPEAKING_CRITERION_FC', 'Độ trôi chảy và mạch lạc (FC)'),
    ('DEMO_SPEAKING_CRITERION_GRA', 'Ngữ pháp đa dạng và chính xác khi nói (GRA)'),
    ('DEMO_SPEAKING_CRITERION_LR', 'Vốn từ vựng khi nói (LR)'),
    ('DEMO_SPEAKING_CRITERION_PR', 'Phát âm (PR)')
) AS renamed (code, name)
WHERE point.code = renamed.code;

-- IELTS question types keep their English name in brackets because the exam prints them that way.
UPDATE topics AS topic
SET name = renamed.name, updated_at = CURRENT_TIMESTAMP
FROM (VALUES
    ('DEMO_LISTENING', 'Bài mẫu IELTS Listening'),
    ('DEMO_READING', 'Bài mẫu IELTS Reading'),
    ('LISTENING_6_5_DETAIL', 'Thông tin bị sửa và mục đích người nói'),
    ('PREMIUM_MATCHING_INFO', 'Tìm đoạn chứa thông tin (Matching Information)'),
    ('PREMIUM_SENTENCE_COMPLETION', 'Hoàn thành câu (Sentence Completion)'),
    ('READING_6_5_INFERENCE', 'Suy luận có căn cứ và diễn đạt lại'),
    ('SPEAKING_FRAMEWORK', 'Khung kỹ năng Speaking (B1-C1)'),
    ('WRITING_6_5_DISCUSSION', 'Bàn luận hai quan điểm (Task 2)')
) AS renamed (code, name)
WHERE topic.code = renamed.code;

UPDATE lessons SET title = 'Rút ra suy luận có căn cứ', updated_at = CURRENT_TIMESTAMP
WHERE code = 'R65-I1' AND title = 'Drawing supported inferences';
