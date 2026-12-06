ALTER TABLE snippets
    ADD COLUMN search_vector tsvector
    GENERATED ALWAYS AS (
        to_tsvector('simple', coalesce(title, '') || ' ' || coalesce(content, '') || ' ' || coalesce(language, ''))
    ) STORED;

CREATE INDEX snippets_search_vector_idx ON snippets USING GIN (search_vector);
