-- 已存在的开发库（H2 MODE=MySQL）补列，可重复执行；新建库由 schema.sql 直接建全
-- 仅由 application-dev.yml 挂载，MySQL 生产库请使用等价 ALTER 语句

ALTER TABLE schedule_template ADD COLUMN IF NOT EXISTS daily_project_card_count INT NOT NULL DEFAULT 4;
ALTER TABLE schedule_template ADD COLUMN IF NOT EXISTS daily_project_question_count INT NOT NULL DEFAULT 1;

ALTER TABLE user_setting ADD COLUMN IF NOT EXISTS daily_project_card_count INT NOT NULL DEFAULT 4;
ALTER TABLE user_setting ADD COLUMN IF NOT EXISTS daily_project_question_count INT NOT NULL DEFAULT 1;

ALTER TABLE interview_question ADD COLUMN IF NOT EXISTS q_type TINYINT NOT NULL DEFAULT 0;
ALTER TABLE interview_question ADD COLUMN IF NOT EXISTS followups TEXT;
ALTER TABLE interview_question ADD COLUMN IF NOT EXISTS pitfalls TEXT;

ALTER TABLE card ADD COLUMN IF NOT EXISTS card_type TINYINT NOT NULL DEFAULT 0;
ALTER TABLE card ADD COLUMN IF NOT EXISTS proj_background VARCHAR(500);
ALTER TABLE card ADD COLUMN IF NOT EXISTS proj_duty VARCHAR(500);
ALTER TABLE card ADD COLUMN IF NOT EXISTS proj_solution TEXT;
ALTER TABLE card ADD COLUMN IF NOT EXISTS proj_tradeoff TEXT;
ALTER TABLE card ADD COLUMN IF NOT EXISTS proj_result VARCHAR(500);

ALTER TABLE daily_study_plan ADD COLUMN IF NOT EXISTS project_question_ids VARCHAR(500);
ALTER TABLE daily_study_plan ADD COLUMN IF NOT EXISTS project_card_ids VARCHAR(1000);
ALTER TABLE daily_study_plan ADD COLUMN IF NOT EXISTS project_question_total INT NOT NULL DEFAULT 0;
ALTER TABLE daily_study_plan ADD COLUMN IF NOT EXISTS project_question_done INT NOT NULL DEFAULT 0;
ALTER TABLE daily_study_plan ADD COLUMN IF NOT EXISTS project_card_total INT NOT NULL DEFAULT 0;
ALTER TABLE daily_study_plan ADD COLUMN IF NOT EXISTS project_card_done INT NOT NULL DEFAULT 0;

-- 分类全覆盖 + 复习必做：计划行记住哪些 id 属于复习位
ALTER TABLE daily_study_plan ADD COLUMN IF NOT EXISTS question_review_ids VARCHAR(500);
ALTER TABLE daily_study_plan ADD COLUMN IF NOT EXISTS card_review_ids VARCHAR(1000);
ALTER TABLE daily_study_plan ADD COLUMN IF NOT EXISTS project_question_review_ids VARCHAR(500);
ALTER TABLE daily_study_plan ADD COLUMN IF NOT EXISTS project_card_review_ids VARCHAR(1000);
