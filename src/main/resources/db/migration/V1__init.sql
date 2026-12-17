-- [INPUT]: PostgreSQL
-- [OUTPUT]: 项目和评审快照
-- [POS]: 首次建库
-- [PROTOCOL]: Update this header on change, then check AGENTS.md
CREATE TABLE project (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name text NOT NULL,
    path text NOT NULL UNIQUE
);
CREATE TABLE review (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    project_id bigint NOT NULL REFERENCES project,
    revision text NOT NULL,
    model text NOT NULL,
    patch text NOT NULL,
    status text NOT NULL,
    report text,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX review_recent ON review(project_id, id DESC);
