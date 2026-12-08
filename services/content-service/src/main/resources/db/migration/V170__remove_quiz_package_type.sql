-- The QUIZ package type is gone: it had no publishing rules, no learner screen and no grading of its own.
-- A package of that type is deleted with its versions, sections and question links; the questions stay in the bank.
-- Assessment refuses to drop its own QUIZ type while any QUIZ attempt exists, so release Assessment first: this
-- migration never removes a package a learner has already sat.
DELETE FROM content_packages WHERE package_type = 'QUIZ';

ALTER TABLE content_packages DROP CONSTRAINT content_packages_package_type_check;
ALTER TABLE content_packages ADD CONSTRAINT content_packages_package_type_check
    CHECK (package_type IN ('MOCK_TEST', 'PLACEMENT_TEST', 'PRACTICE_SET', 'LESSON', 'TOPIC_TEST',
                            'COURSE_TEST', 'PRACTICE_TEST'));
