-- UK and US pronunciation audio keys for the catalog words that still have none (the topic words added by V46).
-- Same key as V35: vocabulary/pronunciation/{uk,us}/<slug>.mp3, where the slug is the lower-case lemma with every run
-- of characters other than a-z and 0-9 turned into a dash. V46 words are letters only, so their slug is the word.
-- The mp3 files must be in the "media" bucket at those keys; scripts/upload-pronunciation-audio.ps1 uploads them.
-- A key that is already set is left alone.

UPDATE vocabulary_items item
SET audio_uk_reference = coalesce(item.audio_uk_reference, 'vocabulary/pronunciation/uk/' || audio.slug || '.mp3'),
    audio_us_reference = coalesce(item.audio_us_reference, 'vocabulary/pronunciation/us/' || audio.slug || '.mp3'),
    updated_at = CURRENT_TIMESTAMP
FROM (
    SELECT id, trim(BOTH '-' FROM regexp_replace(lower(normalized_lemma), '[^a-z0-9]+', '-', 'g')) AS slug
    FROM vocabulary_items
    WHERE audio_uk_reference IS NULL OR audio_us_reference IS NULL
) audio
WHERE item.id = audio.id
  AND audio.slug <> '';

-- Updating thousands of rows leaves their entries in the pending list of the trigram index, and the planner prices
-- that list as a cost, so word search falls back to a sequential scan until autovacuum runs. Merge it now.
SELECT gin_clean_pending_list('idx_vocabulary_items_active_lemma_trgm');
