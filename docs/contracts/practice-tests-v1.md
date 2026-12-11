# Free practice tests v1

The practice-test catalog (`POST /api/content/practice-tests/search`) includes `requiredFeatureKey` on each card. A non-null value marks a Premium test; the catalog remains visible to all learners.

For a tagged test, learner routes require active Premium before returning prompt content:

- `GET /api/content/sections/{sectionId}` (Reading passage)
- `GET /api/content/practice-tests/{packageVersionId}/sections/{sectionId}/writing-task`
- `GET /api/content/practice-tests/{packageVersionId}/sections/{sectionId}/speaking-task`

A learner without Premium receives HTTP 403 with `details.code = PREMIUM_REQUIRED` and the message `Đề này dành cho tài khoản Premium. Nâng cấp để luyện đề này.` If Access cannot confirm Premium, the route returns HTTP 503 with `details.code = ENTITLEMENT_UNAVAILABLE` and `Chưa kiểm tra được gói Premium. Vui lòng thử lại sau.` Free tests do not call Access. CONTENT_AUTHOR retains its existing access and bypasses the learner entitlement lookup. EXAMINER does not read the practice-test catalog; its screens live in the examiner area.

The task routes return only the public task content. Answer specifications, grading explanations and transcripts remain governed by their existing submission and result contracts.

Assessment also enforces Premium at `POST /api/assessments/attempts` for any supported package whose
`requiredFeatureKey` is non-null: practice, topic, course and placement tests. The Content metadata and Access lookup
are read before the attempt transaction; `403 PREMIUM_REQUIRED` or `503 ENTITLEMENT_UNAVAILABLE` (in `details.code`)
leave no attempt, section or question snapshot. Untagged starts skip the Access lookup. Mock exams continue to use
their dedicated start/eligibility route and Premium gate. An already-started attempt retains its existing ownership
and snapshot behavior; this change adds no entitlement check inside attempt transactions.
