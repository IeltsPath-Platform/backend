# Phase 11 frontend implementation report (Content Author writing authoring)

Repo: `frontend`, branch `feat/writing-learning-redesign`. No shell was available: nothing was run (no vitest, tsc, eslint). Everything below was checked by reading only. Controller must run `npm run typecheck`, `npx vitest run src/features/admin`, `npx eslint src/features/admin`.

## Files changed (src/features/admin/...)

Question editor
- `questions/lib/versionForm.ts`: `EssayTask` adds `SHORT`; form state gets `shortFormat`, `checklist`; `maxWords` and `chartFacts` are reused for SHORT. New `SHORT_FORMATS`, `checklistProblems`, `buildShortSpec`; `buildVersionRequest(type, form, context?)` takes optional `{ knowledgePointCodes }` to check item KPs belong to the question. `formStateFromVersion` reads SHORT specs; `describeAnswerSpec` prints `Viết ngắn · <nhãn dạng> · X–Y từ · N mục checklist`. TASK_1/TASK_2 branches unchanged.
- `questions/lib/labels.ts`: `SHORT_FORMAT_LABEL`; server error texts for `ESSAY_SHORT_INVALID`, `ESSAY_CHECKLIST_INVALID`.
- `questions/components/VersionForm.tsx`: "Viết ngắn" in "Dạng bài"; for SHORT: "Hình thức viết ngắn", min/max words, "Số liệu biểu đồ" (optional), no "Band đạt", checklist editor. zod schema validates per field in Vietnamese (empty list, duplicate codes, KP not linked to question, >4 distinct KPs, `min<=max`). KP codes of the question are resolved from the form's linked KP ids via `fetchKnowledgeTree`, only while task = SHORT (no extra request for other forms).
- `questions/components/ShortChecklistEditor.tsx` (new): add / remove / move up / move down; fields `Mã mục n`, `KP của mục n` (select of the question's own KPs only), `Tiêu chí mục n`.
- `questions/questions.css`: `.qb-checklist*`.
- Tests: `questions/lib/versionForm.test.ts` (extended), `questions/components/VersionForm.test.tsx` (new).

Lesson errors
- `lessons/lib/lessonErrors.ts`: `ESSAY_SHORT_INVALID`, `ESSAY_CHECKLIST_INVALID` in both the error-code map and the publish-issue map; `ESSAY_TASK_INVALID` kept. Test: `lessons/lib/lessonErrors.test.ts` (new).

Package preview
- `packages/components/PackagePreview.tsx`: SHORT shows summary line plus checklist list (`Checklist chấm bài`: code · KP code — criterion); no band. Test: `packages/components/PackagePreview.test.tsx` (new).

Package creation
- `packages/components/PackageCreateForm.tsx`: for PRACTICE_SET an `AdminSwitch` "Gói ôn (không gắn bài học)". On: course/topic/lesson fields hidden and not required, body sends `lessonId: null`, code suggestion drops the lesson. Off: unchanged (course, topic, lesson required). API and types already accept `lessonId: null` for PRACTICE_SET, no change there. Tests added to `PackageCreateForm.test.tsx` (standalone sends `lessonId:null`; switching off asks for the lesson again; switch only for PRACTICE_SET).

"Đề ôn Writing theo KP"
- `packages/pages/WritingReviewSetsPage.tsx` (new), `packages/lib/writingReviewCoverage.ts` (new), route `/content-author/writing-review-sets` in `AdminRoutes.tsx` (inside the CONTENT_AUTHOR area, same guard as neighbours), `adminMenu.ts` item with `offMenu: true` (roles CONTENT_AUTHOR; kept out of the sidebar so the existing sidebar/menu tests are untouched), link from the paragraph in `PackagesPage.tsx`.
- Shows per KP: prompt count, packages, badge "Dưới 3 đề" (`MIN_PROMPTS_PER_KNOWLEDGE_POINT = 3`), summary line, switch "Chỉ hiện KP dưới 3 đề". Active Writing KPs from the knowledge tree are listed even with 0 prompts.
- Tests: `packages/pages/WritingReviewSetsPage.test.tsx`, `packages/lib/writingReviewCoverage.test.ts`.

AI-result report review
- `work-queue/api/aiResultReportReviewApi.ts`: `readAiResult` also reads `checklist[] {code, judgment, excerpt, reason}` (unknown judgment becomes `NOT_ASSESSED`).
- `work-queue/components/AiResultReportModal.tsx`: when a checklist is present, table "Checklist viết ngắn" (Mục, Đánh giá: Đạt / Chưa đạt / Chưa xác định, Trích dẫn, Lý do) replaces the band badge and criteria table; summary text still shown. Test added to `work-queue/pages/WorkQueuePage.reports.test.tsx`.

## Gaps for the backend half
1. Package list API (`GET /api/content/admin/packages`) returns no knowledge points and no question task, and cannot filter by KP or by "no lesson". The page therefore: lists `type=PRACTICE_SET&skill=WRITING`, keeps `lessonId === null` client-side, and calls the version preview endpoint once per published review package (batches of 6) to read each SHORT checklist. Not counted: packages with no published version (shown as "N gói chưa xuất bản (chưa tính)"). When the backend adds `knowledgePointId` (and ideally a per-KP count) this page should switch to it and drop the per-package preview calls.
2. No course / stage filter on the KP view: standalone review packages carry no course or topic in the list payload.
3. Server error codes for SHORT are anticipated as `ESSAY_SHORT_INVALID` and `ESSAY_CHECKLIST_INVALID`; unknown codes fall back to the server message (existing behaviour). If the backend picks other codes, add them to `labels.ts` ERROR_TEXT and `lessonErrors.ts`.
4. Preview endpoint must keep returning the full `answerSpec` (with `checklist`) for SHORT items; the preview and KP view depend on it.
5. Result API for reported SHORT results must send `checklist` inside the stored `result` (read by `readAiResult`) and `overallBand: null`.
6. Max lengths used client-side for a checklist item (code 64, criterion 500, chart facts 2000 reused) are my own limits; align them with the server's.

## Not verified / risks
- Nothing compiled or run. Highest-risk spots for type or test failures: `VersionForm.tsx` (schema factory signature, `useAdminResource` + `useMemo` deps), `VersionForm.test.tsx` (picker dialog interaction copied from `QuestionDetailPage.test.tsx`), `WritingReviewSetsPage.test.tsx` (row text queries), `PackagePreview.test.tsx` (list item `textContent` with `·` and `—`).
- `VersionForm` now mounts one extra `useAdminResource` (resolves immediately with an empty tree when the task is not SHORT): may emit act warnings in tests that end synchronously; no assertion depends on it.
- `describeAnswerSpec` prints the Vietnamese format label (e.g. "Viết đoạn") instead of the raw enum.
- `examiner-review/lib/reviewLabels.ts` still labels unknown tasks "Chưa rõ Task"; a SHORT label was not added (out of the listed scope).
- Not touched: `package.json`, configs, any other role's access.

## Unresolved questions
- Should the KP view be a sidebar item (currently off-menu, reachable from "Đề & gói câu hỏi")? Making it a sidebar item requires updating `AdminSidebar.test.tsx`, `adminMenu.groups.test.ts`, `adminMenu.test.ts`.
