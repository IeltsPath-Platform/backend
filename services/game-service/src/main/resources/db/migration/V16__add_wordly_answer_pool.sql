-- The words an endless match draws its answers from once the first ones are used. Null on finite matches and on matches
-- started before this column existed: those keep drawing from the whole dictionary of the match.
ALTER TABLE game_matches ADD COLUMN wordly_answer_version VARCHAR(64)
    REFERENCES game_wordly_dictionaries(version);
