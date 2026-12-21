-- 知行 服务端表结构（H2 MODE=MySQL 与 MySQL 8 通用，可重复执行）

CREATE TABLE IF NOT EXISTS sys_user (
  id            BIGINT NOT NULL AUTO_INCREMENT,
  username      VARCHAR(64) NOT NULL,
  password_hash VARCHAR(100) NOT NULL,
  nickname      VARCHAR(64),
  role          VARCHAR(16) NOT NULL DEFAULT 'USER',
  status        TINYINT NOT NULL DEFAULT 1,
  created_at    DATETIME NOT NULL,
  PRIMARY KEY (id),
  UNIQUE (username)
);

CREATE TABLE IF NOT EXISTS schedule_template (
  id                          BIGINT NOT NULL AUTO_INCREMENT,
  name                        VARCHAR(64) NOT NULL,
  items                       TEXT,
  daily_question_count        INT NOT NULL DEFAULT 2,
  daily_card_count            INT NOT NULL DEFAULT 10,
  daily_project_card_count    INT NOT NULL DEFAULT 4,
  daily_project_question_count INT NOT NULL DEFAULT 1,
  day_reset_hour              INT NOT NULL DEFAULT 4,
  is_default                  TINYINT NOT NULL DEFAULT 0,
  status                      TINYINT NOT NULL DEFAULT 1,
  created_at                  DATETIME,
  updated_at                  DATETIME,
  PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS user_setting (
  id                          BIGINT NOT NULL AUTO_INCREMENT,
  user_id                     BIGINT NOT NULL,
  daily_question_count        INT NOT NULL DEFAULT 2,
  daily_card_count            INT NOT NULL DEFAULT 10,
  daily_project_card_count    INT NOT NULL DEFAULT 4,
  daily_project_question_count INT NOT NULL DEFAULT 1,
  day_reset_hour              INT NOT NULL DEFAULT 4,
  template_id                 BIGINT,
  created_at                  DATETIME,
  updated_at                  DATETIME,
  PRIMARY KEY (id),
  UNIQUE (user_id)
);

CREATE TABLE IF NOT EXISTS habit_item (
  id           BIGINT NOT NULL AUTO_INCREMENT,
  user_id      BIGINT NOT NULL,
  name         VARCHAR(64) NOT NULL,
  icon         VARCHAR(16),
  sort_order   INT NOT NULL DEFAULT 0,
  required     TINYINT NOT NULL DEFAULT 1,
  remind_time  VARCHAR(5),
  status       TINYINT NOT NULL DEFAULT 1,
  created_at   DATETIME,
  PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_habit_item_user ON habit_item (user_id, status);

CREATE TABLE IF NOT EXISTS habit_log (
  id             BIGINT NOT NULL AUTO_INCREMENT,
  user_id        BIGINT NOT NULL,
  habit_item_id  BIGINT NOT NULL,
  biz_date       DATE NOT NULL,
  done           TINYINT NOT NULL DEFAULT 0,
  done_at        DATETIME,
  PRIMARY KEY (id),
  UNIQUE (user_id, habit_item_id, biz_date)
);

CREATE TABLE IF NOT EXISTS interview_question (
  id           BIGINT NOT NULL AUTO_INCREMENT,
  direction    VARCHAR(16) NOT NULL,
  q_type       TINYINT NOT NULL DEFAULT 0,
  category     VARCHAR(32),
  sub_category VARCHAR(32),
  title        VARCHAR(500) NOT NULL,
  answer       TEXT,
  followups    TEXT,
  pitfalls     TEXT,
  difficulty   VARCHAR(16),
  status       TINYINT NOT NULL DEFAULT 1,
  updated_by   BIGINT,
  created_at   DATETIME,
  updated_at   DATETIME,
  PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_question_filter ON interview_question (direction, category, status);

CREATE TABLE IF NOT EXISTS question_log (
  id          BIGINT NOT NULL AUTO_INCREMENT,
  user_id     BIGINT NOT NULL,
  question_id BIGINT NOT NULL,
  biz_date    DATE NOT NULL,
  grade       TINYINT NOT NULL,
  reviewed_at DATETIME,
  PRIMARY KEY (id),
  UNIQUE (user_id, question_id, biz_date)
);

CREATE TABLE IF NOT EXISTS card_group (
  id          BIGINT NOT NULL AUTO_INCREMENT,
  user_id     BIGINT,
  direction   VARCHAR(16),
  name        VARCHAR(64) NOT NULL,
  description VARCHAR(200),
  status      TINYINT NOT NULL DEFAULT 1,
  updated_by  BIGINT,
  created_at  DATETIME,
  PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS card (
  id             BIGINT NOT NULL AUTO_INCREMENT,
  group_id       BIGINT NOT NULL,
  user_id        BIGINT,
  card_type      TINYINT NOT NULL DEFAULT 0,
  front          VARCHAR(500) NOT NULL,
  back           TEXT,
  proj_background VARCHAR(500),
  proj_duty       VARCHAR(500),
  proj_solution   TEXT,
  proj_tradeoff   TEXT,
  proj_result     VARCHAR(500),
  tags           VARCHAR(128),
  status         TINYINT NOT NULL DEFAULT 1,
  updated_by     BIGINT,
  created_at     DATETIME,
  PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_card_group ON card (group_id, status);

CREATE TABLE IF NOT EXISTS card_review (
  id            BIGINT NOT NULL AUTO_INCREMENT,
  user_id       BIGINT NOT NULL,
  card_id       BIGINT NOT NULL,
  biz_date      DATE NOT NULL,
  grade         TINYINT NOT NULL,
  interval_days INT NOT NULL DEFAULT 1,
  due_date      DATE,
  round         INT NOT NULL DEFAULT 1,
  reviewed_at   DATETIME,
  PRIMARY KEY (id),
  UNIQUE (user_id, card_id, biz_date)
);
CREATE INDEX IF NOT EXISTS idx_review_due ON card_review (user_id, due_date);

CREATE TABLE IF NOT EXISTS daily_study_plan (
  id                      BIGINT NOT NULL AUTO_INCREMENT,
  user_id                 BIGINT NOT NULL,
  biz_date                DATE NOT NULL,
  question_ids            VARCHAR(500),
  card_ids                VARCHAR(1000),
  project_question_ids    VARCHAR(500),
  project_card_ids        VARCHAR(1000),
  question_review_ids     VARCHAR(500),
  card_review_ids         VARCHAR(1000),
  project_question_review_ids VARCHAR(500),
  project_card_review_ids VARCHAR(1000),
  question_total          INT NOT NULL DEFAULT 0,
  question_done           INT NOT NULL DEFAULT 0,
  card_total              INT NOT NULL DEFAULT 0,
  card_done               INT NOT NULL DEFAULT 0,
  project_question_total  INT NOT NULL DEFAULT 0,
  project_question_done   INT NOT NULL DEFAULT 0,
  project_card_total      INT NOT NULL DEFAULT 0,
  project_card_done       INT NOT NULL DEFAULT 0,
  updated_at              DATETIME,
  PRIMARY KEY (id),
  UNIQUE (user_id, biz_date)
);

CREATE TABLE IF NOT EXISTS checkin_record (
  id           BIGINT NOT NULL AUTO_INCREMENT,
  user_id      BIGINT NOT NULL,
  biz_date     DATE NOT NULL,
  life_done    TINYINT NOT NULL DEFAULT 0,
  study_done   TINYINT NOT NULL DEFAULT 0,
  status       TINYINT NOT NULL DEFAULT 0,
  completed_at DATETIME,
  PRIMARY KEY (id),
  UNIQUE (user_id, biz_date)
);
