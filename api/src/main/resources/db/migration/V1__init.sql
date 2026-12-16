CREATE TABLE analysis (
    id               UUID         PRIMARY KEY,
    ecosystem        VARCHAR(16)  NOT NULL,
    dependency_count INTEGER      NOT NULL,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_analysis_created_at ON analysis (created_at);
