package com.ieltspath.content.application.port;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** The passages and transcripts a lesson holds in its asset blocks, and the writing of new ones. */
public interface LessonSourceStore {

    /**
     * One passage or transcript of a lesson. {@code type} is PASSAGE or TRANSCRIPT; {@code blockId} is the asset block
     * that holds it and {@code sortOrder} the position of that block. {@code knowledgePointIds} are the points of the
     * lesson the author tied it to: a hint of what to write from it, never a limit.
     */
    record Source(UUID assetId, UUID blockId, int sortOrder, String type, String text, List<UUID> knowledgePointIds) {
    }

    /** The sources of the lesson, in lesson order: passages with text and audio with a transcript. */
    List<Source> eligible(UUID lessonId);

    /** The source with this asset id, only when a block of this lesson holds it. */
    Optional<Source> find(UUID lessonId, UUID assetId);

    /** The exercise blocks of the lesson that hold a writing question; they take one question and nothing else. */
    Set<UUID> essayBlockIds(UUID lessonId);

    /** Stores a passage as an asset and returns its id. It is not yet in any block. */
    UUID createPassage(String text);

    /** Stores an uploaded recording with its transcript as an asset and returns its id. It is not yet in any block. */
    UUID createAudio(String mediaReference, int durationSeconds, String transcript);
}
