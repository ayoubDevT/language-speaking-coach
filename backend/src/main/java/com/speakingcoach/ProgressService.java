package com.speakingcoach;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.time.OffsetDateTime;
import java.util.*;

@Service
public class ProgressService {
 public record Point(long sessionId,OffsetDateTime date,long exerciseId,String title,String language,String source,int fluencyScore,Integer pronunciationScore,double wordsPerMinute) {}
 public record Progress(String source,String language,List<Point> points,Double averageFluency,Double averagePronunciation,Integer fluencyChange) {}
 public record Outcome(long studentId,long sessionId,OffsetDateTime date,long exerciseId,String title,String language,String status,String report) {}
 private final JdbcTemplate db;private final ObjectMapper json;
 public ProgressService(JdbcTemplate db,ObjectMapper json) {this.db=db;this.json=json;}
 private final org.springframework.jdbc.core.RowMapper<Outcome> mapper=(rs,n)->new Outcome(rs.getLong("student_id"),rs.getLong("id"),rs.getObject("created_at",OffsetDateTime.class),rs.getLong("exercise_id"),rs.getString("title"),rs.getString("language"),rs.getString("analysis_status"),rs.getString("report_json"));
 private static final String SELECT="SELECT s.*,e.title,e.language FROM practice_session s JOIN exercise e ON e.id=s.exercise_id";
 public List<Outcome> personal(long student) {return db.query(SELECT+" WHERE s.student_id=? ORDER BY s.created_at DESC,s.id DESC LIMIT 1000",mapper,student);}
 public List<Outcome> classroom(long classroom) {return db.query(SELECT+" JOIN enrollment m ON m.class_id=s.class_id AND m.student_id=s.student_id WHERE s.class_id=? AND s.created_at>=m.joined_at ORDER BY s.created_at DESC,s.id DESC LIMIT 1000",mapper,classroom);}
 public static void validate(String source,String language) {
  if(!Set.of("N8N","DEMO").contains(source) || !Set.of("all","fr","en").contains(language))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Filtre invalide.");
 }
 public Progress summarize(List<Outcome> outcomes,String source,String language) {
  validate(source,language);List<Point> points=new ArrayList<>();
  for(var session:outcomes) {
   if(!session.status().equals("COMPLETED") || session.report()==null || (!language.equals("all") && !session.language().equals(language)))continue;
   try {
    var report=json.readValue(session.report(),AnalysisModels.Report.class);
    if(!report.source().equals(source))continue;
    points.add(new Point(session.sessionId(),session.date(),session.exerciseId(),session.title(),session.language(),report.source(),report.metrics().fluencyScore(),report.pronunciationScore(),report.metrics().wordsPerMinute()));
   }catch(java.io.IOException e) {throw new IllegalStateException("Rapport sauvegardé illisible",e);}
  }
  points.sort(Comparator.comparing(Point::date).thenComparingLong(Point::sessionId));
  Double fluency=points.isEmpty()?null:points.stream().mapToInt(Point::fluencyScore).average().orElseThrow();
  Double pronunciation=points.stream().map(Point::pronunciationScore).filter(Objects::nonNull).mapToInt(Integer::intValue).average().stream().boxed().findFirst().orElse(null);
  Integer change=points.size()<2?null:points.getLast().fluencyScore()-points.getFirst().fluencyScore();
  return new Progress(source,language,points,fluency,pronunciation,change);
 }
 public AnalysisModels.Report teacherReport(long classroom,long student,long sessionId) {
  var record=db.query("SELECT s.report_json FROM practice_session s JOIN enrollment m ON m.class_id=s.class_id AND m.student_id=s.student_id WHERE s.class_id=? AND s.student_id=? AND s.id=? AND s.created_at>=m.joined_at AND s.analysis_status='COMPLETED'",(rs,n)->rs.getString(1),classroom,student,sessionId).stream().findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
  try {return json.readValue(record,AnalysisModels.Report.class);}catch(java.io.IOException e){throw new IllegalStateException("Rapport sauvegardé illisible",e);}
 }
}
