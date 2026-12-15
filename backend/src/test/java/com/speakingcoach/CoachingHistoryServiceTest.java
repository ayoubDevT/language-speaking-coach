package com.speakingcoach;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import java.time.OffsetDateTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class CoachingHistoryServiceTest {
 @Autowired CoachingHistoryService history;
 @Autowired AccountRepository accounts;
 @Autowired PracticeSessionRepository sessions;
 @Autowired AnalysisRepository reports;
 @Autowired ExerciseRepository exercises;
 @Autowired ClassroomRepository classes;
 @Autowired JdbcTemplate db;
 @Autowired ObjectMapper json;
 long student,other,teacher;
 CoachController.Exercise reading;
 @BeforeEach void setup() {
  student=account("STUDENT");other=account("STUDENT");teacher=account("TEACHER");
  reading=exercises.findById(1).orElseThrow();
 }
 long account(String role) {return accounts.create("Private name",UUID.randomUUID()+"@example.com","unused",role).id();}
 long report(long who,Long classroom,int exercise,int score,Integer pronunciation,String source)throws Exception {
  var session=sessions.create(who,exercise,30,classroom);
  var report=new AnalysisModels.Report(session.id(),source,30,"Private transcript",List.of(),.9,
   new FluencyService.Metrics(120,2,1,3,score),pronunciation,List.of(),List.of(),List.of("Private advice"),null);
  assertTrue(reports.claim(session.id(),"fixture"));
  assertTrue(reports.complete(session.id(),"fixture",json.writeValueAsString(report)));
  return session.id();
 }
 @Test void usesFiveRecentComparableRealReportsAndComputesRates()throws Exception {
  for(int score=40;score<=70;score+=5)report(student,null,1,score,score==55?null:80,"N8N");
  var current=sessions.create(student,1,3);
  var summary=history.summarize(student,current,reading);
  assertEquals(5,summary.sessionCount());assertEquals("PERSONAL",summary.scope());
  assertEquals(60,summary.averageFluencyScore());assertEquals(80,summary.averagePronunciationScore());
  assertEquals(120,summary.averageWordsPerMinute());assertEquals(4,summary.averagePausesPerMinute());
  assertEquals(6,summary.averageHesitationsPerMinute());assertEquals(20,summary.fluencyChange());
  var fields=json.valueToTree(summary);
  assertFalse(fields.has("studentId"));assertFalse(fields.has("sessionId"));
  assertFalse(fields.has("transcript"));assertFalse(fields.has("email"));
  assertFalse(json.writeValueAsString(summary).contains("Private"));
 }
 @Test void excludesOtherAccountsDemoCurrentLanguageTypeLevelAndClassResults()throws Exception {
  report(student,null,1,65,null,"N8N");
  report(other,null,1,1,1,"N8N");report(student,null,1,99,99,"DEMO");
  report(student,null,4,1,1,"N8N");report(student,null,2,1,1,"N8N");
  var harder=exercises.create(teacher,new ClassroomController.NewExercise("fr","READING","C1","Harder","Read","Bonjour"));
  report(student,null,(int)harder.id(),1,1,"N8N");
  var classroom=classes.create(teacher,"Private classroom");classes.join(classroom.id(),student);
  report(student,classroom.id(),1,1,1,"N8N");
  sessions.create(student,1,3);
  long currentId=report(student,null,1,1,1,"N8N");
  var summary=history.summarize(student,sessions.find(student,currentId).orElseThrow(),reading);
  assertEquals(1,summary.sessionCount());assertEquals(65,summary.averageFluencyScore());
  assertNull(summary.averagePronunciationScore());assertNull(summary.fluencyChange());
 }
 @Test void classContextNeverUsesPrivateOtherClassOrPreviousEnrollmentResults()throws Exception {
  var classroom=classes.create(teacher,"Current classroom");classes.join(classroom.id(),student);classes.join(classroom.id(),other);
  var another=classes.create(teacher,"Another classroom");classes.join(another.id(),student);
  report(student,null,1,99,99,"N8N");report(student,another.id(),1,99,99,"N8N");
  long previous=report(student,classroom.id(),1,99,99,"N8N");
  db.update("UPDATE practice_session SET created_at=? WHERE id=?",OffsetDateTime.now().minusDays(1),previous);
  report(other,classroom.id(),1,99,99,"N8N");
  report(student,classroom.id(),1,62,71,"N8N");
  var current=sessions.create(student,1,3,classroom.id());
  var summary=history.summarize(student,current,reading);
  assertEquals("CLASSROOM",summary.scope());assertEquals(1,summary.sessionCount());
  assertEquals(62,summary.averageFluencyScore());assertEquals(71,summary.averagePronunciationScore());
 }
 @Test void firstAnalysisHasNoInventedScoresAndLegacyReportsRemainReadable()throws Exception {
  var current=sessions.create(student,1,3);
  var summary=history.summarize(student,current,reading);
  assertEquals(0,summary.sessionCount());assertNull(summary.averageFluencyScore());
  assertNull(summary.averagePronunciationScore());assertNull(summary.averageWordsPerMinute());assertNull(summary.fluencyChange());
  long legacy=report(student,null,1,70,80,"N8N");
  var stored=json.readTree(reports.read(legacy).report());((com.fasterxml.jackson.databind.node.ObjectNode)stored).remove("history");
  db.update("UPDATE practice_session SET report_json=? WHERE id=?",json.writeValueAsString(stored),legacy);
  summary=history.summarize(student,current,reading);
  assertEquals(1,summary.sessionCount());assertEquals(70,summary.averageFluencyScore());
 }
 @Test void ignoresUnreadableOrInvalidPriorReports()throws Exception {
  report(student,null,1,60,null,"N8N");
  long invalid=report(student,null,1,200,1,"N8N");
  long unreadable=report(student,null,1,80,80,"N8N");
  db.update("UPDATE practice_session SET report_json=? WHERE id=?","not-json",unreadable);
  var current=sessions.create(student,1,3);
  var summary=history.summarize(student,current,reading);
  assertEquals(1,summary.sessionCount());assertEquals(60,summary.averageFluencyScore());
 }
}
