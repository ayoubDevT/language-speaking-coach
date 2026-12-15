ALTER TABLE practice_session ADD COLUMN analysis_status VARCHAR(20) NOT NULL DEFAULT 'NOT_STARTED' CHECK (analysis_status IN ('NOT_STARTED','PROCESSING','COMPLETED','FAILED'));
ALTER TABLE practice_session ADD COLUMN analysis_started_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE practice_session ADD COLUMN analysis_request_id VARCHAR(36);
ALTER TABLE practice_session ADD COLUMN report_json TEXT;
