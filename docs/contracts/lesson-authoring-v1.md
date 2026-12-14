# Lesson authoring API v1

Lesson authoring routes require `CONTENT_AUTHOR`. They operate on the content service's lesson records. The
learner-facing `/internal/learning-content/lessons/**` response remains unchanged.

## List lessons for a topic

`GET /api/content/admin/topics/{topicId}/lessons` returns all lesson states ordered by `sortOrder`, with `id`, `code`,
`title`, `summary`, `summaryMarkdown`, `status`, `sortOrder`, `estimatedMinutes`, `blockCount`, and
`knowledgePointIds`. An unknown topic returns `404`.

## Create and edit lessons

`POST /api/content/admin/topics/{topicId}/lessons` creates a `DRAFT` lesson and returns its authoring detail. It accepts:

```json
{
  "code": "READING-INFERENCE-1",
  "title": "Finding an inference",
  "summary": "Read for implied meaning.",
  "summaryMarkdown": "Optional longer lesson summary.",
  "estimatedMinutes": 12,
  "sortOrder": 1
}
```

`code` may be omitted or blank while lesson code generation is enabled; the service generates it from the parent topic's
code and the topic-scoped sequence. When generation is disabled, `code` is required. An enabled locked setting rejects a
manually supplied code that differs from the current suggestion with `409 CODE_LOCKED`.

`sortOrder` defaults to the last lesson position for the topic. Duplicate codes and topic/order conflicts return `409`.

`GET /api/content/admin/lessons/{lessonId}` returns the full authoring detail, including all blocks and question
versions in any publication state. The detail includes IDs for existing blocks so clients can keep them stable.

`PUT /api/content/admin/lessons/{lessonId}` replaces the lesson's `title`, `summary`, `summaryMarkdown`, and
`estimatedMinutes`. It is allowed in any lesson state and returns the updated detail.

`PUT /api/content/admin/topics/{topicId}/lessons/order` accepts `{ "lessonIds": ["<id>", "<id>"] }`, which must
contain every lesson of the topic exactly once. It returns `204`; unknown, duplicate, or incomplete IDs return `409`
with `details.code = LESSON_SORT_CONFLICT`.

## Knowledge points

`PUT /api/content/admin/lessons/{lessonId}/knowledge-points` accepts
`{ "knowledgePointIds": ["<active-knowledge-point-id>"] }` and replaces the lesson's KP set. Every ID must exist and
be `ACTIVE`; an invalid set returns `422` with `details.code = LESSON_BLOCK_INVALID`.

## Blocks

`POST /api/content/admin/lessons/{lessonId}/blocks` creates a block and returns it, including the generated `id`.
`PUT /api/content/admin/lessons/{lessonId}/blocks/{blockId}` updates the block in place and always returns the same
`id`. `DELETE` at that path returns `204`. `PUT /api/content/admin/lessons/{lessonId}/blocks/order` accepts
`{ "blockIds": ["<id>", "<id>"] }`, must include each block exactly once, and returns `204`.

`POST /api/content/admin/lessons/{lessonId}/passages` with `{ "text": "<passage>" }` stores the text as a passage asset and adds
it to the end of the lesson as an `ASSET` block in one step; it returns the lesson like `POST /blocks` (`201`). The text is 1 to
50,000 characters, otherwise `400`; if the block cannot be added no asset is kept. It works on a published lesson too, as a text block does.

`POST /api/content/admin/lessons/{lessonId}/audio` with `{ "mediaReference": "<key>", "durationSeconds": 61, "transcript": "<text>" }` does the
same for a recording. The client first uploads the file with `POST /api/content/admin/media/audio` and sends the returned key. These three
fields are required: the length is 1 to 7,200 seconds and the transcript 1 to 50,000 characters, otherwise `400`. The learner gets the
transcript only after completing the lesson.

Both accept an optional `knowledgePointIds`: the points of the lesson the source is meant for (a point the lesson does not have is refused
with `422`). They are a hint for choosing a source when asking the AI for questions; they do not limit the choice and count for no learner result.

`GET /api/content/admin/lessons/{lessonId}/question-sources` returns what an author needs to ask the AI for questions:
`sources` (`assetId`, `blockId`, `sortOrder`, `type` `PASSAGE` or `TRANSCRIPT`, `words`, `excerpt` of 160 characters, `knowledgePointIds` it is tied to) for the
passages with text and the audio with a transcript, in lesson order, and `points` (`knowledgePointId`, `sourceType`: `PASSAGE`,
`TRANSCRIPT` or `null` when the point is not written from a text) for each knowledge point of the lesson.

Block request fields are selected by `blockType`:

```json
{
  "blockType": "TEXT",
  "textContent": "Read the passage and identify the implied claim.",
  "knowledgePointIds": ["<active-knowledge-point-id>"],
  "sortOrder": 1
}
```

`ASSET` uses `assetId`; `VOCABULARY` uses `vocabularySenseIds`; `EXERCISE` uses `questionVersionIds`. Only `TEXT`
and `ASSET` accept `knowledgePointIds`; those of an `ASSET` must be points of the lesson. A block must supply the field matching its type and no incompatible type-specific fields.
Updating an exercise block may also include `expectedQuestionVersionIds`; if it differs from the saved list, the API
returns `409 BLOCK_CHANGED` without saving.
Invalid client block data returns `422` with `details.code = LESSON_BLOCK_INVALID`.

`TEXT`, `ASSET`, and `VOCABULARY` blocks may be edited or removed in any lesson state. For an `EXERCISE` block,
changing its questions or removing the block is allowed only while the lesson is `DRAFT`; otherwise the API returns
`409` with `details.code = LESSON_EXERCISE_LOCKED`. Block order may be changed in any state. Reordering uses a
temporary sort range inside the same transaction so existing negative vocabulary sort positions cannot collide.

A question has one home. Adding or changing the questions of an `EXERCISE` block is refused with `409` and
`details.code = QUESTION_ALREADY_OWNED` (`details.questionVersionIds` lists them) when any of them already belongs to
another exercise block or to a package section. The block being changed does not count against itself.

## Publish and archive

`POST /api/content/admin/lessons/{lessonId}/publish` validates the full lesson and returns the updated detail when
successful. A lesson must have at least one active KP and one block; every exercise must be valid, each attached
question version must be `PUBLISHED` with `purpose = LEARNING` and not owned by another lesson or package, each TEXT
block KP must be active, and each vocabulary sense must exist in Library. Invalid lessons return `422` with
`details.code = LESSON_NOT_PUBLISHABLE` and an `issues` array of safe reason codes. An unavailable Library Service
returns `503`.

An exercise block holds either auto-graded questions or exactly one essay question. An essay block is valid when its
question is a Task 1 or Task 2 prompt (a `passBand` from 4.0 to 9.0 in half-band steps; Task 1 also needs `chartFacts`
and a chart image), or a short writing prompt (`answerSpec.task = "SHORT"`, added 2026-12-07), which has no `passBand`.
The `issues` array names what is wrong with an essay block:

| Issue | Meaning |
| --- | --- |
| `ESSAY_TASK_INVALID` | The block mixes questions, has none, or its Task 1 / Task 2 prompt lacks a valid band, chart facts or chart image. |
| `ESSAY_SHORT_INVALID` | A short writing prompt has an unknown `format`, a `minWords` / `maxWords` pair that is not `1 ≤ min ≤ max`, or `chartFacts` over 2,000 characters. |
| `ESSAY_CHECKLIST_INVALID` | The checklist of a short writing prompt is empty, repeats an item `code`, has an item without a `criterion` or `knowledgePointCode`, names a knowledge point the question is not mapped to, or names more than 4 different knowledge points. |

A short writing block is checked with the same rules as publishing the question version (see
[question-publication-v1](question-publication-v1.md)), against the knowledge points the question is mapped to.

`POST /api/content/admin/lessons/{lessonId}/questions/publish-drafts` publishes every valid DRAFT question version in
the lesson's exercise blocks atomically and returns `{ "publishedCount": N }`. If any question cannot be published,
none are published.

`POST /api/content/admin/lessons/{lessonId}/archive` archives the lesson and returns its updated detail. Learning
then omits the lesson from learner-facing reads.

## Documents uploaded as files

A lesson document is either a link (`url`) or a PDF the author uploaded (`fileKey`), never both. A slide is always an uploaded PDF.

`POST /api/content/admin/media/document` (multipart field `file`, `CONTENT_AUTHOR` only) stores a PDF in the private
premium bucket under `lesson-document/{userId}/{uuid}.pdf` and returns `201 { mediaReference, contentType, sizeBytes }`.
The file is checked by its bytes (`%PDF-`), not by the type the client claims. The response carries no public URL.
Errors: `400 EMPTY_FILE`, `400 UNSUPPORTED_DOCUMENT`, `413 DOCUMENT_TOO_LARGE` (limit 20 MB), `503 STORAGE_UNAVAILABLE`.

`POST /api/content/admin/lessons/{lessonId}/resources` takes `{ type: "DOCUMENT" | "SLIDE", title, fileKey, sortOrder }` to attach the
upload. Both types use `POST /api/content/admin/media/document` and the `lesson-document/` key prefix. The key must be one this author uploaded and must exist in storage; a key of another author, outside
`lesson-document/`, with a path trick, or whose file is missing returns `400`. A slide with a `url`, or a body with both
`url` and `fileKey`, returns `400`. V152 deleted all existing slide links and the database now rejects slide rows without a file key.

`PUT .../resources/{resourceId}` of a file resource takes `{ title, sortOrder }` and no `url`; to replace the file, delete the
resource and add a new one. Deleting a file resource removes its file after the row is committed; a failed cleanup is logged
and never fails the delete.

Reads (`GET .../resources`, the internal learner read, and the write responses) return `url` and `fileKey` per resource. For a
file, `url` is a signed download link valid for 15 minutes (`content.media.premium-url-ttl-seconds`) and `fileKey` is set; for a
link, `fileKey` is `null`. Signing happens in Content on the internal read that Learning calls after its lesson access check, so
a learner who cannot read the lesson never gets a link. Do not log or store these links.

## Reorder slides or documents

`PUT /api/content/admin/lessons/{lessonId}/resources/order` with body `{ "type": "SLIDE" | "DOCUMENT", "resourceIds": ["<uuid>"] }`
returns `204`. `resourceIds` must be exactly the lesson's resources of that type, each once; anything else returns `400`.
The resources of that type get orders `0..n-1` in one transaction. Resources of the other type are not touched.

All mutations serialize on the lesson row using `SELECT ... FOR UPDATE`. Replacing lesson or block order is atomic.

## Topic sort order

A topic's `sortOrder` is its position among siblings: topics with the same parent (roots share one group) must have
different orders. Creating a topic, or changing its parent or order, to a value another sibling already holds returns
`409` with `details.code = "SORT_ORDER_TAKEN"`. The other topic is never moved. Saving a topic without changing its parent
or order is not checked, so existing data is not blocked by this rule.

### Reordering topics

`PUT /api/content/admin/topics/order` (also under `/api/content/topics/order`), `CONTENT_AUTHOR` only, puts all topics
of one parent in a new order in a single transaction. A swap done with two single saves would be refused by the rule
above, so a client moves a topic with this call.

```json
{ "parentTopicId": null, "topicIds": ["<uuid>", "<uuid>", "<uuid>"] }
```

- `parentTopicId` is the parent whose children are ordered; `null` (or left out) means the top-level topics, which are
  one group across all courses.
- `topicIds` must name **every** topic of that group exactly once and nothing else, in the wanted order. A missing,
  extra, repeated or foreign id, or an empty list, returns `400` and changes nothing. An unknown parent returns `404`.
- The group keeps the sort orders it already uses and hands them out in the new sequence, so other groups and the gaps
  between numbers stay as they were. A group whose sort orders are not all distinct (older data has ties, mostly among
  top-level topics) is numbered one after another from its smallest order, which also removes the tie.
- Returns `204`. Read the tree again for the stored orders. Topics whose position did not change are not written.
- It does not change a topic's parent. Moving a topic to another parent is still a `PUT /{id}` with the new
  `parentTopicId` and a free `sortOrder`.
