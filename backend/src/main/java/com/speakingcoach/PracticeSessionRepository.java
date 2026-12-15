package com.speakingcoach;
import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.jdbc.core.*;
import org.springframework.jdbc.support.*;
import org.springframework.stereotype.Repository;
@Repository
public class PracticeSessionRepository {
 public record Session(long id,long exerciseId,String title,String language,double duration,OffsetDateTime consentAt,OffsetDateTime createdAt,String analysisStatus,Long classId) {}
 private final JdbcTemplate db;
 public PracticeSessionRepository(JdbcTemplate db) {this.db=db;}
 private final RowMapper<Session> mapper=(rs,n)->new Session(rs.getLong("id"),rs.getLong("exercise_id"),rs.getString("title"),rs.getString("language"),rs.getDouble("duration_seconds"),rs.getObject("consent_at",OffsetDateTime.class),rs.getObject("created_at",OffsetDateTime.class),rs.getString("analysis_status"),rs.getObject("class_id",Long.class));
 private static final String SELECT="SELECT s.*, e.title, e.language FROM practice_session s JOIN exercise e ON e.id=s.exercise_id WHERE s.student_id=?";
 public List<Session> list(long studentId) {return db.query(SELECT+" ORDER BY s.created_at DESC, s.id DESC LIMIT 100",mapper,studentId);}
 public Optional<Session> find(long studentId,long id) {return db.query(SELECT+" AND s.id=?",mapper,studentId,id).stream().findFirst();}
 public Session create(long studentId,long exerciseId,double duration) {return create(studentId,exerciseId,duration,null);}
 public Session create(long studentId,long exerciseId,double duration,Long classId) {
  KeyHolder key=new GeneratedKeyHolder();
  db.update(connection->{var st=connection.prepareStatement("INSERT INTO practice_session(student_id,exercise_id,duration_seconds,consent_at,class_id) VALUES (?,?,?,CURRENT_TIMESTAMP,?)",new String[]{"id"});st.setLong(1,studentId);st.setLong(2,exerciseId);st.setDouble(3,duration);st.setObject(4,classId);return st;},key);
  return find(studentId,Objects.requireNonNull(key.getKey()).longValue()).orElseThrow();
 }
}
