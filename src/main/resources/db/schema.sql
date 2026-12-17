-- [INPUT]: 空 PostgreSQL 数据库。
-- [OUTPUT]: V5 全量业务表结构，不含 Flyway 元数据。
-- [POS]: 独立初始化脚本。应用首次启动使用 Flyway 迁移。
-- [PROTOCOL]: Update this header on change, then check AGENTS.md
BEGIN;
CREATE TABLE project (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name text NOT NULL,
    path text NOT NULL,
    remote text,
    visited timestamptz DEFAULT now(),
    description text DEFAULT '',
    preferred_branch text DEFAULT 'HEAD',
    preferred_model text,
    preferred_rule text,
    deleted_at timestamptz
);

CREATE TABLE review (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    project_id bigint NOT NULL REFERENCES project,
    revision text NOT NULL,
    model text NOT NULL,
    patch text NOT NULL,
    status text NOT NULL,
    report text,
    created_at timestamptz NOT NULL DEFAULT now(),
    provider text,
    instructions text,
    done int DEFAULT 0,
    total int DEFAULT 1,
    tokens int DEFAULT 0,
    score int,
    event text UNIQUE,
    skipped text DEFAULT '',
    parameters text DEFAULT '',
    retry_of bigint REFERENCES review,
    finished_at timestamptz,
    failed_patch text,
    coverage text DEFAULT '',
    deleted_at timestamptz
);

CREATE TABLE issue (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    review_id bigint REFERENCES review NOT NULL,
    severity text NOT NULL,
    category text NOT NULL,
    file text NOT NULL,
    line int NOT NULL,
    title text NOT NULL,
    description text NOT NULL,
    suggestion text NOT NULL,
    state text NOT NULL DEFAULT 'OPEN',
    deleted_at timestamptz
);

CREATE INDEX review_recent ON review(project_id, id DESC);
CREATE INDEX issue_review ON issue(review_id);
CREATE UNIQUE INDEX project_active_path ON project(path) WHERE deleted_at IS NULL;
COMMIT;
