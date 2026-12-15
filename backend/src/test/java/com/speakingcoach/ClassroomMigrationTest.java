package com.speakingcoach;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class ClassroomMigrationTest {
 @Test void upgradesExistingReportsWithoutSharingHistoricalSessions() {
  String url="jdbc:h2:mem:upgrade-"+UUID.randomUUID()+";DB_CLOSE_DELAY=-1";
  Flyway.configure().dataSource(url,"sa","").target("3").load().migrate();
  var db=new JdbcTemplate(new DriverManagerDataSource(url,"sa",""));
  db.update("INSERT INTO app_user(name,email,password_hash,role) VALUES ('Existing','existing@example.com','existing-hash','STUDENT')");
  long student=db.queryForObject("SELECT id FROM app_user WHERE email='existing@example.com'",Long.class);
  String report="{\"source\":\"DEMO\",\"transcript\":\"ancien rapport\"}";
  db.update("INSERT INTO practice_session(student_id,exercise_id,duration_seconds,consent_at,analysis_status,report_json) VALUES (?,1,3,CURRENT_TIMESTAMP,'COMPLETED',?)",student,report);
  Flyway.configure().dataSource(url,"sa","").load().migrate();
  assertEquals(6,db.queryForObject("SELECT COUNT(*) FROM exercise",Integer.class));
  assertEquals(report,db.queryForObject("SELECT report_json FROM practice_session WHERE student_id=?",String.class,student));
  assertNull(db.queryForObject("SELECT class_id FROM practice_session WHERE student_id=?",Long.class,student));
  assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM classroom",Integer.class));
  assertEquals("existing-hash",db.queryForObject("SELECT password_hash FROM app_user WHERE id=?",String.class,student));
 }
}
