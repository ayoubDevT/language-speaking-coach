package com.speakingcoach;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.io.ByteArrayOutputStream;
import java.util.*;

@Component
public class N8nSpeechProvider implements SpeechProvider {
    private final String mode, url, token, workflow;
    private final ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NEVER).build();
    public N8nSpeechProvider(ObjectMapper json,String mode,String url,String token) {
        this(json,mode,url,token,"standard");
    }
    @org.springframework.beans.factory.annotation.Autowired
    public N8nSpeechProvider(ObjectMapper json, @Value("${coach.ai.mode:disabled}") String mode,
                            @Value("${coach.ai.webhook-url:}") String url, @Value("${coach.ai.webhook-token:}") String token,
                            @Value("${coach.ai.workflow:standard}") String workflow) {
        if (!Set.of("disabled", "demo", "n8n").contains(mode)) throw new IllegalArgumentException("AI_MODE invalide");
        if (!Set.of("standard", "oral-coach").contains(workflow)) throw new IllegalArgumentException("N8N_WORKFLOW invalide");
        this.json=json; this.mode=mode; this.url=url; this.token=token; this.workflow=workflow;
        if (mode.equals("n8n")) {
            URI uri=URI.create(url);
            boolean local="http".equals(uri.getScheme()) && Set.of("localhost","127.0.0.1","[::1]").contains(uri.getHost());
            if ((!"https".equals(uri.getScheme()) && !local) || uri.getHost()==null || uri.getUserInfo()!=null || uri.getFragment()!=null || uri.getQuery()!=null)
                throw new IllegalArgumentException("Configurer un webhook HTTPS (HTTP localhost autorisé), sans secret dans l’URL.");
            if(workflow.equals("standard") && token.isBlank())throw new IllegalArgumentException("N8N_WEBHOOK_TOKEN requis pour le workflow standard.");
        }
    }
    public String mode() { return mode; }
    public String workflow() {return workflow;}
    public AnalysisModels.ProviderResult analyze(MultipartFile audio, CoachController.Exercise exercise, AnalysisModels.HistorySummary history) throws Exception {
        return analyze(audio,exercise,history,null);
    }
    public AnalysisModels.ProviderResult analyze(MultipartFile audio, CoachController.Exercise exercise, AnalysisModels.HistorySummary history, AnalysisModels.Submission submission) throws Exception {
        if (mode.equals("disabled")) throw new IllegalStateException("Analyse non configurée");
        if (mode.equals("demo")) {
            String text=exercise.language().equals("fr") ? "Bonjour je pratique" : "Hello I practice";
            String[] words=text.split(" ");
            return new AnalysisModels.ProviderResult(3,text,List.of(new FluencyService.Word(words[0],0,.5),new FluencyService.Word(words[1],.7,1.2),new FluencyService.Word(words[2],1.5,2.5)),.85,
                    List.of("Exemple de correction — cette réponse enregistrée ne correspond pas à votre voix."),
                    List.of("Exemple de conseil : entraînez-vous à articuler. Activez n8n pour analyser votre propre enregistrement."));
        }
        String boundary="coach-"+UUID.randomUUID();
        Map<String,Object> metadata=new LinkedHashMap<>();
        metadata.put("language",exercise.language()); metadata.put("exerciseType",exercise.type());
        metadata.put("level",exercise.level()); metadata.put("instruction",exercise.instruction());
        metadata.put("referenceText",exercise.referenceText());
        if(history!=null)metadata.put("history",history);
        var body=new ByteArrayOutputStream();
        if(workflow.equals("oral-coach")) {
            if(submission==null)throw new IllegalArgumentException("Identité de session absente");
            field(body,boundary,"student_id",Long.toString(submission.studentId()));
            field(body,boundary,"student_name",submission.studentName());
            field(body,boundary,"class_id",submission.classId()==null?"":submission.classId().toString());
            field(body,boundary,"language",exercise.language());
            field(body,boundary,"exercise_type",switch(exercise.type()) {case "READING"->"lecture";case "QUESTION"->"question";case "PRESENTATION"->"presentation";default->throw new IllegalArgumentException("Exercice inconnu");});
            field(body,boundary,"reference_text",Objects.toString(exercise.referenceText(),""));
            field(body,boundary,"level",exercise.level());
            field(body,boundary,"instruction",exercise.instruction());
            if(history!=null)field(body,boundary,"history",json.writeValueAsString(history));
        } else field(body,boundary,"metadata",json.writeValueAsString(metadata));
        String mime=audio.getContentType().split(";")[0].toLowerCase(Locale.ROOT);
        String extension=switch(mime) {case "audio/wav","audio/x-wav"->"wav";case "audio/mp4"->"m4a";case "audio/ogg"->"ogg";default->"webm";};
        body.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"audio\"; filename=\"recording."+extension+"\"\r\nContent-Type: "+mime+"\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(audio.getBytes()); body.write(("\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8));
        var builder=HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(110))
                .header("Content-Type","multipart/form-data; boundary="+boundary);
        // The public oral-coach endpoint must not receive any stale credential from another workflow.
        if(workflow.equals("standard"))builder.header("X-Coach-Token",token);
        var request=builder.POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build();
        // Read at most 1 MB from upstream; never return upstream bodies or credentials in errors.
        var pending=http.sendAsync(request, info -> new LimitedBodySubscriber());
        try {
            var response=pending.get(110,java.util.concurrent.TimeUnit.SECONDS);
            if(response.statusCode()!=200)throw new java.io.IOException("Webhook unavailable");
            if(workflow.equals("oral-coach")) {
                var oral=json.readValue(response.body(),OralCoachResult.class);oral.validate();
                var feedback=oral.feedback();
                return new AnalysisModels.ProviderResult(oral.fluencyMetrics().speechSeconds(),oral.transcript(),List.of(),null,
                    feedback.corrections().stream().map(c->c.issue()+" — "+Objects.toString(c.example(),"")+" — "+c.tip()).toList(),
                    List.of(feedback.fluencyAdvice(),feedback.nextExercise()),oral);
            }
            return json.readValue(response.body(),AnalysisModels.ProviderResult.class);
        } catch(java.util.concurrent.ExecutionException e) {
            pending.cancel(true);
            if(e.getCause() instanceof Exception cause)throw cause;
            throw new java.io.IOException("Webhook failed");
        } catch(Exception e) {pending.cancel(true);throw e;}
    }
    private static void field(ByteArrayOutputStream body,String boundary,String name,String value) throws java.io.IOException {
        body.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\""+name+"\"\r\n\r\n"+value+"\r\n").getBytes(StandardCharsets.UTF_8));
    }

}
