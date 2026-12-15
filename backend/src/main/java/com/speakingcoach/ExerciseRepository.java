package com.speakingcoach;
import java.util.*;
import org.springframework.jdbc.core.*;
import org.springframework.stereotype.Repository;
@Repository
public class ExerciseRepository {
 private final JdbcTemplate db;
 public static final RowMapper<CoachController.Exercise> MAPPER=(rs,n) -> new CoachController.Exercise(rs.getLong("id"),rs.getString("language"),rs.getString("type"),rs.getString("level"),rs.getString("title"),rs.getString("instruction"),rs.getString("reference_text"));
 public ExerciseRepository(JdbcTemplate db) { this.db = db; }
 public List<CoachController.Exercise> findAll() { return db.query("SELECT * FROM exercise WHERE created_by IS NULL ORDER BY id",MAPPER); }
 public Optional<CoachController.Exercise> findById(long id) {return db.query("SELECT * FROM exercise WHERE id=?",MAPPER,id).stream().findFirst();}
 public boolean isPublic(long id) { return db.queryForObject("SELECT COUNT(*) FROM exercise WHERE id=? AND created_by IS NULL",Long.class,id)>0; }
 public boolean canAssign(long id,long teacher) {return db.queryForObject("SELECT COUNT(*) FROM exercise WHERE id=? AND (created_by IS NULL OR created_by=?)",Long.class,id,teacher)>0;}
 public boolean exists(long id) {return findById(id).isPresent();}
 public CoachController.Exercise create(long teacher,ClassroomController.NewExercise input) {
  long id=db.queryForObject("SELECT NEXTVAL('exercise_ids')",Long.class);
  db.update("INSERT INTO exercise(id,language,type,level,title,instruction,reference_text,created_by) VALUES (?,?,?,?,?,?,?,?)",id,input.language(),input.type(),input.level(),input.title().strip(),input.instruction().strip(),input.type().equals("READING")?input.referenceText():null,teacher);
  return findById(id).orElseThrow();
 }
}
