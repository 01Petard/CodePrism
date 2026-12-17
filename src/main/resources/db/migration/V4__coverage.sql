-- [INPUT]: 评审快照。
-- [OUTPUT]: 文件覆盖范围、模型参数与重试来源。
-- [POS]: 保留旧任务，扩展执行元数据。
-- [PROTOCOL]: Update this header on change, then check AGENTS.md
ALTER TABLE review ADD COLUMN skipped text DEFAULT '';
ALTER TABLE review ADD COLUMN parameters text DEFAULT '';
ALTER TABLE review ADD COLUMN retry_of bigint REFERENCES review;
ALTER TABLE review ADD COLUMN finished_at timestamptz;
ALTER TABLE review ADD COLUMN failed_patch text;
ALTER TABLE review ADD COLUMN coverage text DEFAULT '';
