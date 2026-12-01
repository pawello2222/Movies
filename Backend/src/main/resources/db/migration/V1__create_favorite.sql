CREATE TABLE favorite
(
    user_id      UUID             NOT NULL,
    movie_id     INTEGER          NOT NULL,
    title        TEXT             NOT NULL,
    poster_path  TEXT,
    release_date DATE,
    vote_average DOUBLE PRECISION NOT NULL,
    created_at   TIMESTAMPTZ      NOT NULL,
    CONSTRAINT favorite_pkey PRIMARY KEY (user_id, movie_id),
    CONSTRAINT favorite_movie_id_positive CHECK (movie_id > 0)
);

-- Favorites are listed per user, newest first.
CREATE INDEX favorite_user_id_created_at_idx ON favorite (user_id, created_at DESC);
