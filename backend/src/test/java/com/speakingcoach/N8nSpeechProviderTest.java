package com.speakingcoach;
import com.sun.net.httpserver.HttpServer;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;
class N8nSpeechProviderTest {
 @Test void sendsMultipartAndValidatesHttpResponse()throws Exception {
  var request=new AtomicReference<String>();var token=new AtomicReference<String>();
  var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
  server.createContext("/hook",exchange->{request.set(new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));token.set(exchange.getRequestHeaders().getFirst("X-Coach-Token"));byte[] data="{\"duration\":2,\"transcript\":\"hello\",\"words\":[{\"text\":\"hello\",\"start\":0,\"end\":1}],\"confidence\":null,\"corrections\":[],\"advice\":[]}".getBytes(StandardCharsets.UTF_8);exchange.sendResponseHeaders(200,data.length);exchange.getResponseBody().write(data);exchange.close();});server.start();
  try {
   var provider=new N8nSpeechProvider(new ObjectMapper(),"n8n","http://127.0.0.1:"+server.getAddress().getPort()+"/hook","test-only-token");
   var exercise=new CoachController.Exercise(1,"en","QUESTION","B1","Q","Speak",null);
   var history=new AnalysisModels.HistorySummary("N8N","PERSONAL","en","QUESTION","B1",2,65.0,null,115.0,3.0,2.0,10);
   var result=provider.analyze(new MockMultipartFile("audio","untrusted-filename","audio/webm;codecs=opus",new byte[]{1,2,3}),exercise,history);
   assertEquals("hello",result.transcript());assertEquals("test-only-token",token.get());assertTrue(request.get().contains("name=\"audio\""));assertTrue(request.get().contains("\"language\":\"en\""));assertFalse(request.get().contains("untrusted-filename"));
   var metadata=new ObjectMapper().readTree(request.get().split("\r\n\r\n",2)[1].split("\r\n--",2)[0]);
   assertEquals(2,metadata.path("history").path("sessionCount").asInt());assertFalse(metadata.has("studentId"));
   assertFalse(metadata.path("history").has("transcript"));
   server.removeContext("/hook");server.createContext("/hook",exchange->{exchange.sendResponseHeaders(401,-1);exchange.close();});
   assertThrows(java.io.IOException.class,()->provider.analyze(new MockMultipartFile("audio","x","audio/webm",new byte[]{1}),exercise,null));
  } finally {server.stop(0);}
 }
 @Test void refusesInsecureRemoteWebhook(){assertThrows(IllegalArgumentException.class,()->new N8nSpeechProvider(new ObjectMapper(),"n8n","http://example.com/hook","token"));}
}
