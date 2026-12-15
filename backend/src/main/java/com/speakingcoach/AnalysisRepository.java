package com.speakingcoach;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.time.OffsetDateTime;

@Repository
public class AnalysisRepository {
    private final JdbcTemplate db;
    public AnalysisRepository(JdbcTemplate db) {this.db=db;}
    public record Stored(String status,String report) {}
    public Stored read(long sessionId) {
        return db.queryForObject("SELECT analysis_status, report_json FROM practice_session WHERE id=?",(rs,n)->new Stored(rs.getString(1),rs.getString(2)),sessionId);
    }
    public boolean claim(long id,String attempt) {
        return db.update("UPDATE practice_session SET analysis_status='PROCESSING', analysis_request_id=?, analysis_started_at=CURRENT_TIMESTAMP WHERE id=? AND (analysis_status IN ('NOT_STARTED','FAILED') OR (analysis_status='PROCESSING' AND analysis_started_at<?))",attempt,id,OffsetDateTime.now().minusMinutes(3))==1;
    }
    public boolean complete(long id,String attempt,String report) {
        return db.update("UPDATE practice_session SET analysis_status='COMPLETED',report_json=? WHERE id=? AND analysis_request_id=?",report,id,attempt)==1;
    }
    public void fail(long id,String attempt) {db.update("UPDATE practice_session SET analysis_status='FAILED' WHERE id=? AND analysis_request_id=?",id,attempt);}
}
