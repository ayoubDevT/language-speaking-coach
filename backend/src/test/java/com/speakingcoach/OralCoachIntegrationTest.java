package com.speakingcoach;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockMultipartFile;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"coach.ai.mode=n8n","coach.ai.workflow=oral-coach","coach.ai.webhook-token=stale-secret-must-not-leak"})
@AutoConfigureMockMvc
class OralCoachIntegrationTest {
    static final HttpServer webhook;
    static final AtomicReference<byte[]> response=new AtomicReference<>();
    static final AtomicReference<String> request=new AtomicReference<>(), token=new AtomicReference<>(), auth=new AtomicReference<>();
    static final AtomicInteger calls=new AtomicInteger(), status=new AtomicInteger(200);
    static {
        try {
            webhook=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
            webhook.createContext("/oral-coach", exchange->{
                calls.incrementAndGet();
                request.set(new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));
                token.set(exchange.getRequestHeaders().getFirst("X-Coach-Token"));
                auth.set(exchange.getRequestHeaders().getFirst("Authorization"));
                byte[] body=response.get();exchange.sendResponseHeaders(status.get(),body.length);
                exchange.getResponseBody().write(body);exchange.close();
            });webhook.start();
        } catch(Exception e) {throw new ExceptionInInitializerError(e);}
    }
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
        r.add("coach.ai.webhook-url",()->"http://127.0.0.1:"+webhook.getAddress().getPort()+"/oral-coach");
    }
    @AfterAll static void stop() {webhook.stop(0);}
    @Autowired MockMvc mvc;
    @Autowired AccountRepository accounts;
    @Autowired PracticeSessionRepository sessions;
    @Autowired AnalysisRepository reports;
    @Autowired ObjectMapper json;
    String email;long id,student;
    MockMultipartFile audio=new MockMultipartFile("audio","never-trust-this-name.wav","audio/wav",new byte[]{0,1,2,3});
    @BeforeEach void setup() throws Exception {
        response.set(getClass().getResourceAsStream("/fixtures/oral-coach-response.json").readAllBytes());
        status.set(200);calls.set(0);
        email="oral-"+UUID.randomUUID()+"@example.com";
        student=accounts.create("Élève Connecté",email,"unused-hash","STUDENT").id();
        id=sessions.create(student,1,8).id();
    }
    @Test void sendsOwnedMultipartWithoutCredentialsAndPersistsTheOriginalReport() throws Exception {
        mvc.perform(get("/api/analysis/config").with(user(email).roles("STUDENT")))
            .andExpect(jsonPath("$.workflow").value("oral-coach"));
        mvc.perform(multipart("/api/sessions/"+id+"/analysis").file(audio).param("consent","true")
            .param("student_id","spoofed").param("student_name","spoofed").param("class_id","spoofed")
            .with(user(email).roles("STUDENT")).with(csrf()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.source").value("N8N"))
            .andExpect(jsonPath("$.oralCoach.scores.pronunciation").value(72.2))
            .andExpect(jsonPath("$.oralCoach.scores.prosody").isEmpty())
            .andExpect(jsonPath("$.metrics.fluencyScore").value(61))
            .andExpect(jsonPath("$.metrics.wordsPerMinute").value(167.6))
            .andExpect(jsonPath("$.metrics.pauseSeconds").isEmpty())
            .andExpect(jsonPath("$.words").isEmpty()).andExpect(jsonPath("$.confidence").isEmpty());
        String sent=request.get();
        assertTrue(sent.contains("name=\"student_id\"\r\n\r\n"+student+"\r\n"));
        assertTrue(sent.contains("name=\"student_name\"\r\n\r\nÉlève Connecté\r\n"));
        assertTrue(sent.contains("name=\"class_id\"\r\n\r\n\r\n"));
        assertTrue(sent.contains("name=\"exercise_type\"\r\n\r\nlecture\r\n"));
        assertTrue(sent.contains("name=\"reference_text\""));assertTrue(sent.contains("name=\"language\"\r\n\r\nfr\r\n"));
        assertTrue(sent.contains("\u0000\u0001\u0002\u0003"));
        assertFalse(sent.contains("spoofed"));assertFalse(sent.contains(email));assertFalse(sent.contains("unused-hash"));
        assertFalse(sent.contains("never-trust-this-name"));assertFalse(sent.contains("name=\"metadata\""));assertFalse(sent.contains("name=\"history\""));
        assertNull(token.get());assertNull(auth.get());
        mvc.perform(get("/api/sessions/"+id+"/analysis").with(user(email).roles("STUDENT")))
            .andExpect(jsonPath("$.status").value("COMPLETED"))
            .andExpect(jsonPath("$.report.oralCoach.feedback.corrections[0].tip").value("Ralentis légèrement sur les nombres."));
        mvc.perform(get("/api/progress").with(user(email).roles("STUDENT")))
            .andExpect(status().isOk()).andExpect(jsonPath("$.points[0].fluencyScore").value(61));
        mvc.perform(multipart("/api/sessions/"+id+"/analysis").file(audio).param("consent","true").with(user(email).roles("STUDENT")).with(csrf()))
            .andExpect(status().isOk());assertEquals(1,calls.get());
    }
    @Test void rejectsProviderFailureInvalidScoresAndMalformedDataThenAllowsRetry() throws Exception {
        for(String invalid:List.of("{\"ok\":false}",new String(response.get(),StandardCharsets.UTF_8).replace("72.2","172.2"),"{}","not json")) {
            response.set(invalid.getBytes(StandardCharsets.UTF_8));
            mvc.perform(multipart("/api/sessions/"+id+"/analysis").file(audio).param("consent","true").with(user(email).roles("STUDENT")).with(csrf()))
                .andExpect(status().isBadGateway());assertEquals("FAILED",reports.read(id).status());
        }
        response.set(getClass().getResourceAsStream("/fixtures/oral-coach-response.json").readAllBytes());
        mvc.perform(multipart("/api/sessions/"+id+"/analysis").file(audio).param("consent","true").with(user(email).roles("STUDENT")).with(csrf()))
            .andExpect(status().isOk());
    }
    @Test void onlySendsNumericalHistoryWithSeparateConsent() throws Exception {
        mvc.perform(multipart("/api/sessions/"+id+"/analysis").file(audio).param("consent","true").param("historyConsent","true").with(user(email).roles("STUDENT")).with(csrf()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.history.sessionCount").value(0));
        assertTrue(request.get().contains("name=\"history\""));assertTrue(request.get().contains("\"sessionCount\":0"));
    }
    @Test void supportsNoTokenOnlyWhenExplicitlySelectingTheNewContract() {
        String url="http://127.0.0.1:"+webhook.getAddress().getPort()+"/oral-coach";
        assertDoesNotThrow(()->new N8nSpeechProvider(json,"n8n",url,"","oral-coach"));
        assertThrows(IllegalArgumentException.class,()->new N8nSpeechProvider(json,"n8n",url,"","standard"));
        assertThrows(IllegalArgumentException.class,()->new N8nSpeechProvider(json,"n8n","http://example.com/hook","","oral-coach"));
    }
}
