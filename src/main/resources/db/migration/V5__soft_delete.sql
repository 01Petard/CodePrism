-- [INPUT]: V4 项目、评审和问题。
-- [OUTPUT]: 删除时间与有效仓库路径唯一索引。
-- [POS]: 保留历史快照，允许重新接入相同路径。
-- [PROTOCOL]: Update this header on change, then check AGENTS.md
ALTER TABLE project ADD COLUMN deleted_at timestamptz;
ALTER TABLE review ADD COLUMN deleted_at timestamptz;
ALTER TABLE issue ADD COLUMN deleted_at timestamptz;
ALTER TABLE project DROP CONSTRAINT project_path_key;
CREATE UNIQUE INDEX project_active_path ON project(path) WHERE deleted_at IS NULL;
