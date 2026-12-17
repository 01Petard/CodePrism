-- [INPUT]: V1 项目与任务。
-- [OUTPUT]: 评审上下文、进度及问题跟踪。
-- [POS]: 工作台的增量迁移。
-- [PROTOCOL]: Update this header on change, then check AGENTS.md
ALTER TABLE project ADD COLUMN remote text;
ALTER TABLE project ADD COLUMN visited timestamptz DEFAULT now();
ALTER TABLE review ADD COLUMN provider text;
ALTER TABLE review ADD COLUMN instructions text;
ALTER TABLE review ADD COLUMN done int DEFAULT 0;
ALTER TABLE review ADD COLUMN total int DEFAULT 1;
ALTER TABLE review ADD COLUMN tokens int DEFAULT 0;
ALTER TABLE review ADD COLUMN score int;
ALTER TABLE review ADD COLUMN event text UNIQUE;
CREATE TABLE issue (
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 review_id bigint REFERENCES review NOT NULL,
 severity text NOT NULL, category text NOT NULL, file text NOT NULL, line int NOT NULL,
 title text NOT NULL, description text NOT NULL, suggestion text NOT NULL,
 state text NOT NULL DEFAULT 'OPEN'
);
CREATE INDEX issue_review ON issue(review_id);
