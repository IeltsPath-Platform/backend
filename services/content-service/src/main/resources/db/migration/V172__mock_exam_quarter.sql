-- The quarter a mock test belongs to, chosen by its content author, as YYYY-Qn; learners filter the mock tests by it.
ALTER TABLE content_packages ADD COLUMN exam_quarter VARCHAR(7);
ALTER TABLE content_packages ADD CONSTRAINT chk_content_packages_exam_quarter
    CHECK (exam_quarter IS NULL OR (package_type = 'MOCK_TEST' AND exam_quarter ~ '^20[0-9]{2}-Q[1-4]$'));

-- The seeded exams are spread over three quarters so the filter has something to show; the labels are illustrative.
UPDATE content_packages SET exam_quarter = CASE
        WHEN code IN ('MOCK-01', 'MOCK-02') THEN '2026-Q4'
        WHEN code IN ('MOCK-03', 'MOCK-04') THEN '2026-Q3'
        ELSE '2026-Q2' END
WHERE package_type = 'MOCK_TEST' AND code IN ('MOCK-01', 'MOCK-02', 'MOCK-03', 'MOCK-04', 'MOCK-05');