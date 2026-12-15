package com.speakingcoach;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest
@AutoConfigureMockMvc
class AccountSecurityTest {
 @Autowired MockMvc mvc;
 @Autowired ObjectMapper json;
 @Autowired AccountRepository accounts;
 @Autowired PasswordEncoder encoder;
 private String email(){return UUID.randomUUID()+"@example.com";}
 private String body(Object value)throws Exception{return json.writeValueAsString(value);}
 private void register(String email)throws Exception {
  mvc.perform(post("/api/auth/register").with(csrf()).contentType("application/json").content(body(Map.of("name","Alice","email",email,"password","A-long-password-2026","role","TEACHER"))))
   .andExpect(status().isCreated()).andExpect(jsonPath("$.role").value("STUDENT")).andExpect(jsonPath("$.passwordHash").doesNotExist());
 }
 @Test void normalizesEmailHashesPasswordAndPreventsRoleEscalation()throws Exception {
  String email=email();register(email.toUpperCase());
  var account=accounts.findByEmail(email).orElseThrow();
  assertNotEquals("A-long-password-2026",account.passwordHash());
  assertTrue(encoder.matches("A-long-password-2026",account.passwordHash()));
  assertEquals("STUDENT",account.role());
  mvc.perform(post("/api/auth/register").with(csrf()).contentType("application/json").content(body(Map.of("name","Alice","email",email,"password","A-long-password-2026")))).andExpect(status().isConflict());
 }
 @Test void loginRotatesSessionAndLogoutInvalidatesAuthentication()throws Exception {
  String email=email();register(email);
  MockHttpSession before=(MockHttpSession)mvc.perform(get("/api/auth/csrf")).andReturn().getRequest().getSession();
  String oldId=before.getId();
  var result=mvc.perform(post("/api/auth/login").session(before).with(csrf()).contentType("application/json").content(body(Map.of("email",email,"password","A-long-password-2026")))).andExpect(status().isOk()).andReturn();
  MockHttpSession session=(MockHttpSession)result.getRequest().getSession();
  assertNotEquals(oldId,session.getId());
  mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email));
  mvc.perform(post("/api/auth/logout").session(session).with(csrf())).andExpect(status().isNoContent());
  assertTrue(session.isInvalid());
  mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
 }
 @Test void rejectsBadCredentialsShortPasswordsAndMissingCsrf()throws Exception {
  mvc.perform(post("/api/auth/register").contentType("application/json").content("{}")).andExpect(status().isForbidden());
  mvc.perform(post("/api/auth/register").with(csrf()).contentType("application/json").content(body(Map.of("name","A","email",email(),"password","short")))).andExpect(status().isBadRequest());
  mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json").content(body(Map.of("email",email(),"password","wrong-password")))).andExpect(status().isUnauthorized());
  mvc.perform(get("/api/sessions")).andExpect(status().isUnauthorized());
 }
 @Test void checksChosenRoleBeforeCreatingAnAuthenticatedSession()throws Exception {
  for(String role:new String[]{"STUDENT","TEACHER"}) {
   String email=email();
   accounts.create("Role Test",email,encoder.encode("A-long-password-2026"),role);
   MockHttpSession before=(MockHttpSession)mvc.perform(get("/api/auth/csrf")).andReturn().getRequest().getSession();
   String otherRole=role.equals("STUDENT")?"TEACHER":"STUDENT";
   mvc.perform(post("/api/auth/login").session(before).with(csrf()).contentType("application/json").content(body(Map.of("email",email,"password","A-long-password-2026","role",otherRole))))
    .andExpect(status().isForbidden());
   mvc.perform(get("/api/auth/me").session(before)).andExpect(status().isUnauthorized());
   mvc.perform(get("/api/teacher/classes").session(before)).andExpect(status().isUnauthorized());
   assertEquals(role,accounts.findByEmail(email).orElseThrow().role());
   var result=mvc.perform(post("/api/auth/login").session(before).with(csrf()).contentType("application/json").content(body(Map.of("email",email,"password","A-long-password-2026","role",role))))
    .andExpect(status().isOk()).andExpect(jsonPath("$.role").value(role)).andReturn();
   MockHttpSession authenticated=(MockHttpSession)result.getRequest().getSession();
   mvc.perform(get("/api/auth/me").session(authenticated)).andExpect(status().isOk()).andExpect(jsonPath("$.role").value(role));
   mvc.perform(get(role.equals("TEACHER")?"/api/teacher/classes":"/api/sessions").session(authenticated)).andExpect(status().isOk());
   mvc.perform(get(role.equals("TEACHER")?"/api/sessions":"/api/teacher/classes").session(authenticated)).andExpect(status().isForbidden());
  }
 }
 @Test void rejectsUnknownLoginRole()throws Exception {
  String email=email();register(email);
  mvc.perform(post("/api/auth/login").with(csrf()).contentType("application/json").content(body(Map.of("email",email,"password","A-long-password-2026","role","ADMIN"))))
   .andExpect(status().isBadRequest());
  mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
 }
 @Test void storesSessionsForAuthenticatedStudentOnly()throws Exception {
  String alice=email(),bob=email();register(alice);register(bob);
  var created=mvc.perform(post("/api/sessions").with(user(alice).roles("STUDENT")).with(csrf()).contentType("application/json").content("{\"exerciseId\":1,\"duration\":12.5,\"consent\":true,\"studentId\":999}"))
   .andExpect(status().isCreated()).andExpect(jsonPath("$.exerciseId").value(1)).andReturn();
  long id=json.readTree(created.getResponse().getContentAsString()).get("id").asLong();
  mvc.perform(get("/api/sessions/"+id).with(user(alice).roles("STUDENT"))).andExpect(status().isOk());
  mvc.perform(get("/api/sessions/"+id).with(user(bob).roles("STUDENT"))).andExpect(status().isNotFound());
  mvc.perform(get("/api/sessions").with(user(bob).roles("STUDENT"))).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
  mvc.perform(get("/api/sessions").with(user(alice).roles("STUDENT"))).andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(id));
  mvc.perform(get("/api/sessions").with(user(alice).roles("TEACHER"))).andExpect(status().isForbidden());
 }
 @Test void rejectsSessionsWithoutConsentOrValidExerciseAndDuration()throws Exception {
  String email=email();register(email);
  for(String content:new String[]{"{\"exerciseId\":1,\"duration\":2,\"consent\":false}","{\"exerciseId\":1,\"duration\":181,\"consent\":true}","{\"exerciseId\":1,\"duration\":0,\"consent\":true}"}){
   mvc.perform(post("/api/sessions").with(user(email).roles("STUDENT")).with(csrf()).contentType("application/json").content(content)).andExpect(status().isBadRequest());
  }
  mvc.perform(post("/api/sessions").with(user(email).roles("STUDENT")).with(csrf()).contentType("application/json").content("{\"exerciseId\":999,\"duration\":2,\"consent\":true}")).andExpect(status().isNotFound());
  mvc.perform(post("/api/sessions").with(user(email).roles("STUDENT")).contentType("application/json").content("{\"exerciseId\":1,\"duration\":2,\"consent\":true}")).andExpect(status().isForbidden());
 }
}
