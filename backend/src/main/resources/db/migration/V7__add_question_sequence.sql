ALTER TABLE questions ALTER COLUMN scheduled_date DROP NOT NULL;
ALTER TABLE questions ADD COLUMN day_number integer;
ALTER TABLE questions ADD CONSTRAINT uk_questions_day_number UNIQUE (day_number);
ALTER TABLE questions ADD CONSTRAINT ck_questions_day_number_positive CHECK (day_number IS NULL OR day_number > 0);
