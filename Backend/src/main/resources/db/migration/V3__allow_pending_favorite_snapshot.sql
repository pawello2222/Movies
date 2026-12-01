-- A favorite can be added while TMDB is unavailable. Its movie snapshot is then filled in later, so until then every
-- snapshot column is NULL. A snapshot is all or nothing: the required fields are set together, and the optional ones
-- only when the snapshot is present.
ALTER TABLE favorite
    ALTER COLUMN title DROP NOT NULL,
    ALTER COLUMN overview DROP NOT NULL,
    ALTER COLUMN vote_average DROP NOT NULL,
    ALTER COLUMN vote_count DROP NOT NULL;

ALTER TABLE favorite
    ADD CONSTRAINT favorite_snapshot_complete CHECK (
        (title IS NOT NULL AND overview IS NOT NULL AND vote_average IS NOT NULL AND vote_count IS NOT NULL)
        OR (title IS NULL AND overview IS NULL AND vote_average IS NULL AND vote_count IS NULL
            AND poster_path IS NULL AND backdrop_path IS NULL AND release_date IS NULL)
    );

-- The snapshot filler looks up favorites still waiting for their snapshot, by movie.
CREATE INDEX favorite_pending_snapshot_idx ON favorite (movie_id, created_at) WHERE title IS NULL;
