package com.speakingcoach;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockMultipartFile;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AnalysisApiTest {
 @Autowired MockMvc mvc;
 @Autowired AccountRepository accounts;
 @Autowired PracticeSessionRepository sessions;
 @Autowired AnalysisRepository reports;
 @MockitoBean SpeechProvider provider;
 String email; long id;
 MockMultipartFile audio=new MockMultipartFile("audio","recording.webm","audio/webm",new byte[]{1,2,3});
 AnalysisModels.ProviderResult valid(){return new AnalysisModels.ProviderResult(3,"Bonjour je pratique",List.of(new FluencyService.Word("Bonjour",0,.5),new FluencyService.Word("je",.7,1.2),new FluencyService.Word("pratique",1.5,2.5)),.8,List.of("Correction"),List.of("Conseil"));}
 @BeforeEach void setUp() throws Exception {
  email=UUID.randomUUID()+"@example.com";var account=accounts.create("Test",email,"unused-test-hash","STUDENT");
  id=sessions.create(account.id(),1,3).id();when(provider.mode()).thenReturn("n8n");when(provider.analyze(any(),any(),any(),any())).thenReturn(valid());
 }
 @Test void persistsReportAndReturnsCachedResult() throws Exception {
  mvc.perform(multipart("/api/sessions/"+id+"/analysis").file(audio).param("consent","true").with(user(email).roles("STUDENT")).with(csrf())).andExpect(status().isOk()).andExpect(jsonPath("$.source").value("N8N")).andExpect(jsonPath("$.metrics.wordsPerMinute").value(60));
  mvc.perform(get("/api/sessions/"+id+"/analysis").with(user(email).roles("STUDENT"))).andExpect(jsonPath("$.status").value("COMPLETED")).andExpect(jsonPath("$.report.transcript").value("Bonjour je pratique"));
  mvc.perform(multipart("/api/sessions/"+id+"/analysis").file(audio).param("consent","true").with(user(email).roles("STUDENT")).with(csrf())).andExpect(status().isOk());
  verify(provider,times(1)).analyze(any(),any(),any(),any());assertNotNull(reports.read(id).report());
 }
 @Test void deniesOtherStudentsTeachersAndMissingCsrf() throws Exception {
  String other=UUID.randomUUID()+"@example.com";accounts.create("Other",other,"unused","STUDENT");
  mvc.perform(get("/api/sessions/"+id+"/analysis").with(user(other).roles("STUDENT"))).andExpect(status().isNotFound());
  mvc.perform(multipart("/api/sessions/"+id+"/analysis").file(audio).param("consent","true").with(user(other).roles("STUDENT")).with(csrf())).andExpect(status().isNotFound());
  mvc.perform(get("/api/sessions/"+id+"/analysis").with(user(email).roles("TEACHER"))).andExpect(status().isForbidden());
  mvc.perform(multipart("/api/sessions/"+id+"/analysis").file(audio).param("consent","true").with(user(email).roles("STUDENT"))).andExpect(status().isForbidden());
  verify(provider,never()).analyze(any(),any(),any(),any());
 }
 @Test void validatesConsentAudioAndConfiguration() throws Exception {
  mvc.perform(multipart("/api/sessions/"+id+"/analysis").file(audio).with(user(email).roles("STUDENT")).with(csrf())).andExpect(status().isBadRequest());
  mvc.perform(multipart("/api/sessions/"+id+"/analysis").file(new MockMultipartFile("audio","x","text/plain",new byte[]{1})).param("consent","true").with(user(email).roles("STUDENT")).with(csrf())).andExpect(status().isUnsupportedMediaType());
  mvc.perform(multipart("/api/sessions/"+id+"/analysis").file(new MockMultipartFile("audio","x","audio/webm",new byte[0])).param("consent","true").with(user(email).roles("STUDENT")).with(csrf())).andExpect(status().isBadRequest());
  when(provider.mode()).thenReturn("disabled");
  mvc.perform(multipart("/api/sessions/"+id+"/analysis").file(audio).param("consent","true").with(user(email).roles("STUDENT")).with(csrf())).andExpect(status().isServiceUnavailable());
  assertEquals("NOT_STARTED",reports.read(id).status());
 }
 @Test void rejectsInvalidProviderResultAndAllowsRetry() throws Exception {
  when(provider.analyze(any(),any(),any(),any())).thenReturn(new AnalysisModels.ProviderResult(181,"hello",valid().words(),.8,List.of(),List.of()));
  mvc.perform(multipart("/api/sessions/"+id+"/analysis").file(audio).param("consent","true").with(user(email).roles("STUDENT")).with(csrf())).andExpect(status().isBadGateway());
  assertEquals("FAILED",reports.read(id).status());assertNull(reports.read(id).report());
  when(provider.analyze(any(),any(),any(),any())).thenReturn(valid());
  mvc.perform(multipart("/api/sessions/"+id+"/analysis").file(audio).param("consent","true").with(user(email).roles("STUDENT")).with(csrf())).andExpect(status().isOk());
 }
 @Test void protectsInFlightAnalysisAndHandlesTimeout() throws Exception {
  assertTrue(reports.claim(id,"other-attempt"));
  mvc.perform(multipart("/api/sessions/"+id+"/analysis").file(audio).param("consent","true").with(user(email).roles("STUDENT")).with(csrf())).andExpect(status().isConflict());
  reports.fail(id,"other-attempt");
  when(provider.analyze(any(),any(),any(),any())).thenThrow(new java.net.http.HttpTimeoutException("timeout"));
  mvc.perform(multipart("/api/sessions/"+id+"/analysis").file(audio).param("consent","true").with(user(email).roles("STUDENT")).with(csrf())).andExpect(status().isGatewayTimeout());
  assertEquals("FAILED",reports.read(id).status());
 }
 @Test void historyIsOptionalConsentedAndPersistedWithTheReport() throws Exception {
  long student=accounts.findByEmail(email).orElseThrow().id();
  long previous=sessions.create(student,1,3).id();
  var prior=new ReportCalculator(new FluencyService()).calculate(previous,"N8N",new CoachController.Exercise(1,"fr","READING","A2","Title","Read","Bonjour je pratique"),valid());
  reports.claim(previous,"fixture");
  reports.complete(previous,"fixture",new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(prior));
  mvc.perform(multipart("/api/sessions/"+id+"/analysis").file(audio).param("consent","true").param("historyConsent","true").with(user(email).roles("STUDENT")).with(csrf()))
   .andExpect(status().isOk()).andExpect(jsonPath("$.history.sessionCount").value(1)).andExpect(jsonPath("$.history.scope").value("PERSONAL"));
  var context=org.mockito.ArgumentCaptor.forClass(AnalysisModels.HistorySummary.class);
  verify(provider).analyze(any(),any(),context.capture(),any());assertEquals(1,context.getValue().sessionCount());
  mvc.perform(get("/api/sessions/"+id+"/analysis").with(user(email).roles("STUDENT")))
   .andExpect(jsonPath("$.report.history.sessionCount").value(1));
  // Cached reports keep the original context; no additional request is made.
  mvc.perform(multipart("/api/sessions/"+id+"/analysis").file(audio).param("consent","true").with(user(email).roles("STUDENT")).with(csrf()))
   .andExpect(jsonPath("$.history.sessionCount").value(1));
  verify(provider,times(1)).analyze(any(),any(),any(),any());
 }
 @Test void noHistoryIsSentWithoutItsSeparateConsentOrInDemoMode() throws Exception {
  mvc.perform(multipart("/api/sessions/"+id+"/analysis").file(audio).param("consent","true").with(user(email).roles("STUDENT")).with(csrf()))
   .andExpect(status().isOk()).andExpect(jsonPath("$.history").isEmpty());
  verify(provider).analyze(any(),any(),isNull(),any());
  reset(provider);when(provider.mode()).thenReturn("demo");when(provider.analyze(any(),any(),any(),any())).thenReturn(valid());
  long next=sessions.create(accounts.findByEmail(email).orElseThrow().id(),1,3).id();
  mvc.perform(multipart("/api/sessions/"+next+"/analysis").file(audio).param("consent","true").param("historyConsent","true").with(user(email).roles("STUDENT")).with(csrf()))
   .andExpect(status().isOk()).andExpect(jsonPath("$.source").value("DEMO")).andExpect(jsonPath("$.history").isEmpty());
  verify(provider).analyze(any(),any(),isNull(),any());
 }

}
