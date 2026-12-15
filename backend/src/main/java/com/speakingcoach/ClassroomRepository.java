package com.speakingcoach;

import org.springframework.jdbc.core.*;
import org.springframework.jdbc.support.*;
import org.springframework.stereotype.Repository;
import java.util.*;

@Repository
public class ClassroomRepository {
 public record Classroom(long id,String name,String teacherName,String inviteCode,int studentCount) {}
 public record Member(long id,String name,String email) {}
 private final JdbcTemplate db;
 public ClassroomRepository(JdbcTemplate db) {this.db=db;}
 private static final String SELECT="SELECT c.*,u.name AS teacher_name,(SELECT COUNT(*) FROM enrollment m WHERE m.class_id=c.id) AS student_count FROM classroom c JOIN app_user u ON u.id=c.teacher_id";
 private final RowMapper<Classroom> mapper=(rs,n)->new Classroom(rs.getLong("id"),rs.getString("name"),rs.getString("teacher_name"),rs.getString("invite_code"),rs.getInt("student_count"));
 public List<Classroom> owned(long teacher) {return db.query(SELECT+" WHERE c.teacher_id=? ORDER BY c.id",mapper,teacher);}
 public Optional<Classroom> owned(long id,long teacher) {return db.query(SELECT+" WHERE c.id=? AND c.teacher_id=?",mapper,id,teacher).stream().findFirst();}
 public List<Classroom> enrolled(long student) {return db.query(SELECT+" WHERE EXISTS (SELECT 1 FROM enrollment m WHERE m.class_id=c.id AND m.student_id=?) ORDER BY c.id",mapper,student).stream().map(c->new Classroom(c.id(),c.name(),c.teacherName(),null,c.studentCount())).toList();}
 public Optional<Classroom> byCode(String code) {return db.query(SELECT+" WHERE c.invite_code=?",mapper,code).stream().findFirst();}
 public Classroom create(long teacher,String name) {
  var key=new GeneratedKeyHolder();String code=UUID.randomUUID().toString().replace("-", "").substring(0,24).toUpperCase(Locale.ROOT);
  db.update(connection->{var st=connection.prepareStatement("INSERT INTO classroom(name,teacher_id,invite_code) VALUES (?,?,?)",new String[]{"id"});st.setString(1,name);st.setLong(2,teacher);st.setString(3,code);return st;},key);
  return owned(Objects.requireNonNull(key.getKey()).longValue(),teacher).orElseThrow();
 }
 public void join(long id,long student) {
  try {db.update("INSERT INTO enrollment(class_id,student_id) VALUES (?,?)",id,student);}catch(org.springframework.dao.DuplicateKeyException ignored) { /* Joining twice is idempotent. */ }
 }
 public boolean isMember(long id,long student) {return db.queryForObject("SELECT COUNT(*) FROM enrollment WHERE class_id=? AND student_id=?",Long.class,id,student)>0;}
 public void leave(long id,long student) {db.update("DELETE FROM enrollment WHERE class_id=? AND student_id=?",id,student);}
 public List<Member> members(long id) {return db.query("SELECT u.id,u.name,u.email FROM enrollment m JOIN app_user u ON u.id=m.student_id WHERE m.class_id=? ORDER BY u.name,u.id",(rs,n)->new Member(rs.getLong(1),rs.getString(2),rs.getString(3)),id);}
 public List<CoachController.Exercise> exercises(long id) {return db.query("SELECT e.* FROM class_exercise a JOIN exercise e ON e.id=a.exercise_id WHERE a.class_id=? ORDER BY a.assigned_at,e.id",ExerciseRepository.MAPPER,id);}
 public void assign(long id,long exercise) {try {db.update("INSERT INTO class_exercise(class_id,exercise_id) VALUES (?,?)",id,exercise);}catch(org.springframework.dao.DuplicateKeyException ignored) {}}
 public boolean assigned(long id,long exercise) {return db.queryForObject("SELECT COUNT(*) FROM class_exercise WHERE class_id=? AND exercise_id=?",Long.class,id,exercise)>0;}
 public void unassign(long id,long exercise) {db.update("DELETE FROM class_exercise WHERE class_id=? AND exercise_id=?",id,exercise);}
}
