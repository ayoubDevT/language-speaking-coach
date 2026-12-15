package com.speakingcoach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest
@AutoConfigureMockMvc
@org.springframework.security.test.context.support.WithMockUser(roles="STUDENT")
class CoachApiTest {
 @Autowired MockMvc mvc;
 @Test void catalogContainsSixExercises() throws Exception {
  mvc.perform(get("/api/exercises")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(6)).andExpect(jsonPath("$[0].language").value("fr")).andExpect(jsonPath("$[3].language").value("en"));
 }
 @Test void evaluatesTimedTranscript() throws Exception {
  mvc.perform(post("/api/fluency").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).contentType("application/json").content("{\"duration\":3,\"words\":[{\"text\":\"euh\",\"start\":0,\"end\":0.4},{\"text\":\"bonjour\",\"start\":1,\"end\":1.5},{\"text\":\"bonjour\",\"start\":2,\"end\":2.5}]}"))
   .andExpect(status().isOk()).andExpect(jsonPath("$.wordsPerMinute").value(60)).andExpect(jsonPath("$.pauses").value(1)).andExpect(jsonPath("$.hesitations").value(2));
 }
 @Test void rejectsInvalidDuration() throws Exception {
  mvc.perform(post("/api/fluency").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).contentType("application/json").content("{\"duration\":0,\"words\":[]}")).andExpect(status().isBadRequest());
 }
}
