package com.speakingcoach;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ClassroomApiTest {
 @Autowired MockMvc mvc; @Autowired ObjectMapper json; @Autowired AccountRepository accounts;
 @Autowired ClassroomRepository classes; @Autowired PracticeSessionRepository sessions; @Autowired JdbcTemplate db;
 AccountRepository.Account teacher,otherTeacher,student,otherStudent; ClassroomRepository.Classroom classroom;
 @BeforeEach void setup(){
  teacher=account("TEACHER");otherTeacher=account("TEACHER");student=account("STUDENT");otherStudent=account("STUDENT");
  classroom=classes.create(teacher.id(),"Classe test");
 }
 AccountRepository.Account account(String role){return accounts.create(role,UUID.randomUUID()+"@example.com","unused",role);}
 String url(){return "/api/teacher/classes/"+classroom.id();}
 long report(long studentId,Long classId,int score,String source,long exercise)throws Exception{
  var session=sessions.create(studentId,exercise,3,classId);
  var report=new AnalysisModels.Report(session.id(),source,3,"Bonjour",List.of(new FluencyService.Word("Bonjour",0,1)),.8,new FluencyService.Metrics(20,0,0,0,score),null,List.of(),List.of(),List.of("Conseil"),null);
  db.update("UPDATE practice_session SET analysis_status='COMPLETED',report_json=? WHERE id=?",json.writeValueAsString(report),session.id());return session.id();
 }
 @Test void teacherCreatesListsAndOwnsClasses()throws Exception{
  mvc.perform(post("/api/teacher/classes").with(user(teacher.email()).roles("TEACHER")).with(csrf()).contentType("application/json").content("{\"name\":\"Nouvelle classe\"}")).andExpect(status().isCreated()).andExpect(jsonPath("$.inviteCode").isNotEmpty());
  mvc.perform(get("/api/teacher/classes").with(user(otherTeacher.email()).roles("TEACHER"))).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
  mvc.perform(get(url()).with(user(otherTeacher.email()).roles("TEACHER"))).andExpect(status().isNotFound());
  mvc.perform(post(url()+"/assignments").with(user(otherTeacher.email()).roles("TEACHER")).with(csrf()).contentType("application/json").content("{\"exerciseId\":1}")).andExpect(status().isNotFound());
 }
 @Test void enforcesRolesCsrfAndInputValidation()throws Exception{
  mvc.perform(get("/api/teacher/classes")).andExpect(status().isUnauthorized());
  mvc.perform(get("/api/teacher/classes").with(user(student.email()).roles("STUDENT"))).andExpect(status().isForbidden());
  mvc.perform(get("/api/progress").with(user(teacher.email()).roles("TEACHER"))).andExpect(status().isForbidden());
  mvc.perform(post("/api/teacher/classes").with(user(teacher.email()).roles("TEACHER")).contentType("application/json").content("{\"name\":\"test\"}")).andExpect(status().isForbidden());
  mvc.perform(post("/api/teacher/classes").with(user(teacher.email()).roles("TEACHER")).with(csrf()).contentType("application/json").content("{\"name\":\" \"}")).andExpect(status().isBadRequest());
 }
 @Test void joinsByCodeIdempotentlyWithoutExposingInviteToStudents()throws Exception{
  for(int i=0;i<2;i++)mvc.perform(post("/api/classes/join").with(user(student.email()).roles("STUDENT")).with(csrf()).contentType("application/json").content(json.writeValueAsString(Map.of("code",classroom.inviteCode().toLowerCase())))).andExpect(status().isNoContent());
  assertEquals(1,classes.members(classroom.id()).size());
  mvc.perform(get("/api/classes").with(user(student.email()).roles("STUDENT"))).andExpect(jsonPath("$[0].classroom.id").value(classroom.id())).andExpect(jsonPath("$[0].classroom.inviteCode").isEmpty());
  mvc.perform(get("/api/classes").with(user(otherStudent.email()).roles("STUDENT"))).andExpect(jsonPath("$.length()").value(0));
  mvc.perform(post("/api/classes/join").with(user(student.email()).roles("STUDENT")).with(csrf()).contentType("application/json").content("{\"code\":\"invalid-code\"}")).andExpect(status().isNotFound());
 }
 @Test void sharesOnlyAssignedClassSessionsAndOwnsReports()throws Exception{
  classes.join(classroom.id(),student.id());classes.assign(classroom.id(),1);
  report(student.id(),null,99,"N8N",1);long shared=report(student.id(),classroom.id(),60,"N8N",1);
  var other=classes.create(otherTeacher.id(),"Other");classes.join(other.id(),student.id());report(student.id(),other.id(),10,"N8N",1);
  mvc.perform(get(url()).with(user(teacher.email()).roles("TEACHER"))).andExpect(jsonPath("$.sessionCount").value(1)).andExpect(jsonPath("$.students[0].progress.averageFluency").value(60)).andExpect(jsonPath("$.students[0].progress.points.length()").value(1));
  mvc.perform(get(url()+"/students/"+student.id()+"/reports/"+shared).with(user(teacher.email()).roles("TEACHER"))).andExpect(status().isOk());
  mvc.perform(get(url()+"/students/"+student.id()+"/reports/"+shared).with(user(otherTeacher.email()).roles("TEACHER"))).andExpect(status().isNotFound());
  mvc.perform(get(url()+"/students/"+otherStudent.id()).with(user(teacher.email()).roles("TEACHER"))).andExpect(status().isNotFound());
 }
 @Test void filtersRealDemoLanguageAndIncompleteSessions()throws Exception{
  report(student.id(),null,50,"N8N",1);report(student.id(),null,80,"N8N",1);
  report(student.id(),null,20,"DEMO",1);report(student.id(),null,90,"N8N",4);sessions.create(student.id(),1,2);
  mvc.perform(get("/api/progress?language=fr").with(user(student.email()).roles("STUDENT"))).andExpect(jsonPath("$.points.length()").value(2)).andExpect(jsonPath("$.averageFluency").value(65)).andExpect(jsonPath("$.fluencyChange").value(30)).andExpect(jsonPath("$.averagePronunciation").isEmpty());
  mvc.perform(get("/api/progress?source=DEMO").with(user(student.email()).roles("STUDENT"))).andExpect(jsonPath("$.points.length()").value(1)).andExpect(jsonPath("$.averageFluency").value(20));
  mvc.perform(get("/api/progress").with(user(otherStudent.email()).roles("STUDENT"))).andExpect(jsonPath("$.points.length()").value(0)).andExpect(jsonPath("$.averageFluency").isEmpty());
  mvc.perform(get("/api/progress?source=ALL").with(user(student.email()).roles("STUDENT"))).andExpect(status().isBadRequest());
 }
 @Test void classExerciseIsPrivateAndRequiresMembershipAndAssignment()throws Exception{
  String input="{\"language\":\"fr\",\"type\":\"READING\",\"level\":\"A2\",\"title\":\"Lecture privée\",\"instruction\":\"Lisez\",\"referenceText\":\"Bonjour le monde\"}";
  var response=mvc.perform(post(url()+"/exercises").with(user(teacher.email()).roles("TEACHER")).with(csrf()).contentType("application/json").content(input)).andExpect(status().isCreated()).andReturn();
  long exercise=json.readTree(response.getResponse().getContentAsString()).get("id").asLong();
  mvc.perform(get("/api/exercises")).andExpect(jsonPath("$.length()").value(6));
  String payload="{\"exerciseId\":"+exercise+",\"duration\":3,\"consent\":true,\"classId\":"+classroom.id()+"}";
  mvc.perform(post("/api/sessions").with(user(student.email()).roles("STUDENT")).with(csrf()).contentType("application/json").content(payload)).andExpect(status().isNotFound());
  classes.join(classroom.id(),student.id());
  mvc.perform(post("/api/sessions").with(user(student.email()).roles("STUDENT")).with(csrf()).contentType("application/json").content(payload)).andExpect(status().isCreated()).andExpect(jsonPath("$.classId").value(classroom.id()));
  mvc.perform(post("/api/sessions").with(user(student.email()).roles("STUDENT")).with(csrf()).contentType("application/json").content("{\"exerciseId\":"+exercise+",\"duration\":3,\"consent\":true}")).andExpect(status().isNotFound());
  var other=classes.create(otherTeacher.id(),"Other");
  mvc.perform(post("/api/teacher/classes/"+other.id()+"/assignments").with(user(otherTeacher.email()).roles("TEACHER")).with(csrf()).contentType("application/json").content("{\"exerciseId\":"+exercise+"}")).andExpect(status().isNotFound());
 }
 @Test void leavingRevokesTeacherAccessButPreservesPersonalHistory()throws Exception{
  classes.join(classroom.id(),student.id());long shared=report(student.id(),classroom.id(),70,"N8N",1);
  mvc.perform(delete("/api/classes/"+classroom.id()+"/membership").with(user(student.email()).roles("STUDENT")).with(csrf())).andExpect(status().isNoContent());
  mvc.perform(get(url()+"/students/"+student.id()+"/reports/"+shared).with(user(teacher.email()).roles("TEACHER"))).andExpect(status().isNotFound());
  mvc.perform(get("/api/progress").with(user(student.email()).roles("STUDENT"))).andExpect(jsonPath("$.points.length()").value(1));
  classes.join(classroom.id(),student.id());db.update("UPDATE practice_session SET created_at=? WHERE id=?",java.time.OffsetDateTime.now().minusDays(1),shared);
  mvc.perform(get(url()).with(user(teacher.email()).roles("TEACHER"))).andExpect(jsonPath("$.sessionCount").value(0));
 }
 @Test void teacherCanRemoveStudentAndUnassignExercise()throws Exception{
  classes.join(classroom.id(),student.id());classes.assign(classroom.id(),1);
  mvc.perform(delete(url()+"/students/"+student.id()).with(user(otherTeacher.email()).roles("TEACHER")).with(csrf())).andExpect(status().isNotFound());
  mvc.perform(delete(url()+"/students/"+student.id()).with(user(teacher.email()).roles("TEACHER")).with(csrf())).andExpect(status().isNoContent());assertFalse(classes.isMember(classroom.id(),student.id()));
  mvc.perform(delete(url()+"/assignments/1").with(user(teacher.email()).roles("TEACHER")).with(csrf())).andExpect(status().isNoContent());assertFalse(classes.assigned(classroom.id(),1));
 }
}
