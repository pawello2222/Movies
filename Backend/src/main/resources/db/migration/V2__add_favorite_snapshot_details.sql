-- Favorites adopted on a new device keep the overview, vote count and backdrop of the snapshot.
-- Existing rows get an empty overview and no votes; the defaults are dropped afterwards, so new rows must set them.
ALTER TABLE favorite
    ADD COLUMN overview      TEXT    NOT NULL DEFAULT '',
    ADD COLUMN vote_count    INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN backdrop_path TEXT;

ALTER TABLE favorite
    ALTER COLUMN overview DROP DEFAULT,
    ALTER COLUMN vote_count DROP DEFAULT;
