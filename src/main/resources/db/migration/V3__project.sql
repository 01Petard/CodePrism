-- [INPUT]: 已登记项目。
-- [OUTPUT]: 项目说明与首选评审配置。
-- [POS]: 保留已有仓库及报告。
-- [PROTOCOL]: Update this header on change, then check AGENTS.md
ALTER TABLE project ADD COLUMN description text DEFAULT '';
ALTER TABLE project ADD COLUMN preferred_branch text DEFAULT 'HEAD';
ALTER TABLE project ADD COLUMN preferred_model text;
ALTER TABLE project ADD COLUMN preferred_rule text;
