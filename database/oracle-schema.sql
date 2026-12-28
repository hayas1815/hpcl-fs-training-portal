-- HPCL Fire & Safety Training Management Portal
-- Oracle 19c/21c/23ai-compatible schema
-- Run as the dedicated FS_TRAINING application schema owner.
-- JPA ddl-auto=update may maintain missing columns, but this script provides an auditable baseline.

ALTER SESSION SET NLS_DATE_FORMAT = 'YYYY-MM-DD';

CREATE TABLE fs_app_user (
  id VARCHAR2(36) PRIMARY KEY,
  username VARCHAR2(60) NOT NULL UNIQUE,
  password_hash VARCHAR2(100) NOT NULL,
  full_name VARCHAR2(120) NOT NULL,
  email VARCHAR2(120),
  user_role VARCHAR2(30) NOT NULL,
  active NUMBER(1) DEFAULT 1 NOT NULL,
  created_at TIMESTAMP NOT NULL
);

CREATE TABLE fs_employee (
  id VARCHAR2(36) PRIMARY KEY,
  emp_no VARCHAR2(8) NOT NULL UNIQUE,
  emp_name VARCHAR2(120) NOT NULL,
  grade VARCHAR2(10) NOT NULL,
  designation VARCHAR2(120) NOT NULL,
  department VARCHAR2(100) NOT NULL,
  section VARCHAR2(100) NOT NULL,
  gender VARCHAR2(10) NOT NULL,
  email VARCHAR2(120) NOT NULL,
  ro_name VARCHAR2(120),
  ro_email VARCHAR2(120),
  active NUMBER(1) DEFAULT 1 NOT NULL,
  created_at TIMESTAMP NOT NULL
);
CREATE INDEX ix_fs_employee_department ON fs_employee(department);
CREATE INDEX ix_fs_employee_name ON fs_employee(emp_name);

CREATE TABLE fs_training_type (
  id VARCHAR2(36) PRIMARY KEY,
  name VARCHAR2(200) NOT NULL,
  frequency_months NUMBER(10),
  recurring_report NUMBER(1) DEFAULT 0 NOT NULL,
  applicable_departments VARCHAR2(500),
  custom_type NUMBER(1) DEFAULT 0 NOT NULL,
  active NUMBER(1) DEFAULT 1 NOT NULL,
  sort_order NUMBER(10) DEFAULT 0 NOT NULL,
  created_at TIMESTAMP NOT NULL
);

CREATE TABLE fs_question (
  id VARCHAR2(36) PRIMARY KEY,
  training_type_id VARCHAR2(36) NOT NULL,
  question_text VARCHAR2(1000) NOT NULL,
  option_a VARCHAR2(500) NOT NULL,
  option_b VARCHAR2(500) NOT NULL,
  option_c VARCHAR2(500) NOT NULL,
  option_d VARCHAR2(500) NOT NULL,
  correct_option VARCHAR2(1) NOT NULL,
  active NUMBER(1) DEFAULT 1 NOT NULL,
  created_at TIMESTAMP NOT NULL,
  CONSTRAINT fk_fs_question_type FOREIGN KEY (training_type_id) REFERENCES fs_training_type(id)
);
CREATE INDEX ix_fs_question_type ON fs_question(training_type_id);

CREATE TABLE fs_training_session (
  id VARCHAR2(36) PRIMARY KEY,
  session_code VARCHAR2(30) NOT NULL UNIQUE,
  access_token VARCHAR2(64) NOT NULL UNIQUE,
  training_type_id VARCHAR2(36) NOT NULL,
  custom_training_name VARCHAR2(160),
  date_from DATE NOT NULL,
  date_to DATE NOT NULL,
  duration_code VARCHAR2(20) NOT NULL,
  training_hours NUMBER(10) NOT NULL,
  venue VARCHAR2(160) NOT NULL,
  assessment_open NUMBER(1) DEFAULT 1 NOT NULL,
  created_by VARCHAR2(60),
  created_at TIMESTAMP NOT NULL,
  CONSTRAINT fk_fs_session_type FOREIGN KEY (training_type_id) REFERENCES fs_training_type(id)
);
CREATE INDEX ix_fs_session_date ON fs_training_session(date_from, date_to);

CREATE TABLE fs_session_trainer (
  id VARCHAR2(36) PRIMARY KEY,
  session_id VARCHAR2(36) NOT NULL,
  trainer_name VARCHAR2(160) NOT NULL,
  employee_no VARCHAR2(8),
  sort_order NUMBER(10) NOT NULL,
  CONSTRAINT fk_fs_trainer_session FOREIGN KEY (session_id) REFERENCES fs_training_session(id) ON DELETE CASCADE
);
CREATE INDEX ix_fs_trainer_session ON fs_session_trainer(session_id);

CREATE TABLE fs_attendance (
  id VARCHAR2(36) PRIMARY KEY,
  session_id VARCHAR2(36) NOT NULL,
  employee_id VARCHAR2(36) NOT NULL,
  att_status VARCHAR2(30) NOT NULL,
  score NUMBER(10),
  total_questions NUMBER(10),
  attempted_at TIMESTAMP,
  added_at TIMESTAMP NOT NULL,
  CONSTRAINT fk_fs_att_session FOREIGN KEY (session_id) REFERENCES fs_training_session(id) ON DELETE CASCADE,
  CONSTRAINT fk_fs_att_employee FOREIGN KEY (employee_id) REFERENCES fs_employee(id),
  CONSTRAINT uk_fs_att_session_emp UNIQUE (session_id, employee_id),
  CONSTRAINT ck_fs_att_status CHECK (att_status IN ('AWAITING_ASSESSMENT','PRESENT','ABSENT'))
);
CREATE INDEX ix_fs_att_employee ON fs_attendance(employee_id);

CREATE TABLE fs_assessment_attempt (
  id VARCHAR2(36) PRIMARY KEY,
  attendance_id VARCHAR2(36) NOT NULL,
  attempt_number NUMBER(10) DEFAULT 1 NOT NULL,
  question_ids VARCHAR2(1000) NOT NULL,
  selected_answers VARCHAR2(60),
  score NUMBER(10),
  passed NUMBER(1),
  started_at TIMESTAMP NOT NULL,
  submitted_at TIMESTAMP,
  CONSTRAINT fk_fs_attempt_att FOREIGN KEY (attendance_id) REFERENCES fs_attendance(id) ON DELETE CASCADE,
  CONSTRAINT uk_fs_attempt_number UNIQUE (attendance_id, attempt_number)
);
CREATE INDEX ix_fs_attempt_attendance ON fs_assessment_attempt(attendance_id);

CREATE TABLE fs_notification_record (
  id VARCHAR2(36) PRIMARY KEY,
  employee_no VARCHAR2(8) NOT NULL,
  recipient_email VARCHAR2(120) NOT NULL,
  session_id VARCHAR2(36),
  notification_type VARCHAR2(30) NOT NULL,
  subject VARCHAR2(200) NOT NULL,
  delivery_status VARCHAR2(30) NOT NULL,
  error_message VARCHAR2(1000),
  created_at TIMESTAMP NOT NULL,
  delivered_at TIMESTAMP,
  CONSTRAINT fk_fs_notification_session FOREIGN KEY (session_id) REFERENCES fs_training_session(id) ON DELETE CASCADE
);
CREATE INDEX ix_fs_notification_employee ON fs_notification_record(employee_no);
CREATE INDEX ix_fs_notification_status ON fs_notification_record(delivery_status);

CREATE TABLE fs_feedback (
  id VARCHAR2(36) PRIMARY KEY,
  attendance_id VARCHAR2(36) NOT NULL UNIQUE,
  trainer_rating NUMBER(10) NOT NULL,
  content_rating NUMBER(10) NOT NULL,
  duration_rating NUMBER(10) NOT NULL,
  facility_rating NUMBER(10) NOT NULL,
  remarks VARCHAR2(2000),
  submitted_at TIMESTAMP NOT NULL,
  CONSTRAINT fk_fs_feedback_att FOREIGN KEY (attendance_id) REFERENCES fs_attendance(id) ON DELETE CASCADE,
  CONSTRAINT ck_fs_feedback_ratings CHECK (
    trainer_rating BETWEEN 1 AND 5 AND content_rating BETWEEN 1 AND 5 AND
    duration_rating BETWEEN 1 AND 5 AND facility_rating BETWEEN 1 AND 5
  )
);

CREATE TABLE fs_password_reset_token (
  id VARCHAR2(36) PRIMARY KEY,
  user_id VARCHAR2(36) NOT NULL,
  token_hash VARCHAR2(64) NOT NULL UNIQUE,
  expires_at TIMESTAMP NOT NULL,
  used_at TIMESTAMP,
  created_at TIMESTAMP NOT NULL,
  CONSTRAINT fk_fs_reset_user FOREIGN KEY (user_id) REFERENCES fs_app_user(id) ON DELETE CASCADE
);
CREATE INDEX ix_fs_reset_user ON fs_password_reset_token(user_id);

CREATE TABLE fs_audit_log (
  id VARCHAR2(36) PRIMARY KEY,
  occurred_at TIMESTAMP NOT NULL,
  actor VARCHAR2(80) NOT NULL,
  action VARCHAR2(60) NOT NULL,
  category VARCHAR2(30) NOT NULL,
  entity_type VARCHAR2(40),
  entity_id VARCHAR2(64),
  entity_label VARCHAR2(255),
  summary VARCHAR2(1000) NOT NULL,
  details_json CLOB,
  undoable NUMBER(1) DEFAULT 0 NOT NULL,
  undo_type VARCHAR2(50),
  undo_payload_json CLOB,
  undone NUMBER(1) DEFAULT 0 NOT NULL,
  undone_at TIMESTAMP,
  undone_by VARCHAR2(80)
);
CREATE INDEX ix_fs_audit_occurred ON fs_audit_log(occurred_at);
CREATE INDEX ix_fs_audit_category ON fs_audit_log(category);

-- Grants are normally assigned to this schema by its DBA. Keep all application tables in FS_TRAINING.
