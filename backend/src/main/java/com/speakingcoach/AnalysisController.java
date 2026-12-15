package com.speakingcoach;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.security.Principal;
import java.util.*;
import java.util.concurrent.Semaphore;

@RestController
@RequestMapping("/api")
public class AnalysisController {
    private final SpeechProvider provider; private final AnalysisRepository reports; private final PracticeSessionRepository sessions;
    private final AccountRepository accounts; private final ExerciseRepository exercises; private final ReportCalculator calculator; private final ObjectMapper json;
    private final CoachingHistoryService history;
    private final Semaphore slots=new Semaphore(4);
    public AnalysisController(SpeechProvider provider,AnalysisRepository reports,PracticeSessionRepository sessions,AccountRepository accounts,ExerciseRepository exercises,ReportCalculator calculator,ObjectMapper json,CoachingHistoryService history) {
        this.provider=provider;this.reports=reports;this.sessions=sessions;this.accounts=accounts;this.exercises=exercises;this.calculator=calculator;this.json=json;this.history=history;
    }
    @GetMapping("/analysis/config") public Map<String,String> config() {return Map.of("mode",provider.mode(),"workflow",Objects.toString(provider.workflow(),"standard"));}
    private PracticeSessionRepository.Session owned(Principal user,long id) {
        long student=accounts.findByEmail(user.getName()).orElseThrow().id();
        return sessions.find(student,id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
    @GetMapping("/sessions/{id}/analysis") public AnalysisModels.State get(Principal user,@PathVariable long id) throws Exception {
        owned(user,id);var stored=reports.read(id);
        return new AnalysisModels.State(stored.status(),stored.report()==null ? null : json.readValue(stored.report(),AnalysisModels.Report.class));
    }
    @PostMapping(value="/sessions/{id}/analysis",consumes="multipart/form-data")
    public AnalysisModels.Report analyze(Principal user,@PathVariable long id,@RequestParam MultipartFile audio,@RequestParam(defaultValue="false") boolean consent,@RequestParam(defaultValue="false") boolean historyConsent) {
        var session=owned(user,id);
        if(!consent)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Consentement d’analyse requis.");
        if(audio.isEmpty() || audio.getSize()>20_000_000)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Audio vide ou trop volumineux.");
        String type=Objects.toString(audio.getContentType(),"").split(";")[0].toLowerCase(Locale.ROOT);
        if(!Set.of("audio/webm","video/webm","audio/ogg","audio/wav","audio/x-wav","audio/mp4").contains(type))throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE,"Format audio non pris en charge.");
        if(provider.mode().equals("disabled"))throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Configurer n8n ou activer explicitement le mode démonstration.");
        if(!slots.tryAcquire())throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Réessayez dans un instant.");
        String attempt=UUID.randomUUID().toString();boolean claimed=false, completed=false;
        try {
            var stored=reports.read(id);
            if(stored.status().equals("COMPLETED"))return json.readValue(stored.report(),AnalysisModels.Report.class);
            claimed=reports.claim(id,attempt);
            if(!claimed)throw new ResponseStatusException(HttpStatus.CONFLICT,"Analyse déjà en cours.");
            var exercise=exercises.findById(session.exerciseId()).orElseThrow();
            var summary=historyConsent && provider.mode().equals("n8n")
                ? history.summarize(accounts.findByEmail(user.getName()).orElseThrow().id(),session,exercise) : null;
            var account=accounts.findByEmail(user.getName()).orElseThrow();
            var result=provider.analyze(audio,exercise,summary,new AnalysisModels.Submission(account.id(),account.name(),session.classId()));
            var report=calculator.calculate(id,provider.mode().equals("demo")?"DEMO":"N8N",exercise,result,summary);
            if(!reports.complete(id,attempt,json.writeValueAsString(report)))throw new ResponseStatusException(HttpStatus.CONFLICT,"Cette analyse a été remplacée.");
            completed=true;
            return report;
        } catch(ResponseStatusException e) {throw e;}
          catch(Exception e) {
            if(e instanceof InterruptedException)Thread.currentThread().interrupt();
            throw new ResponseStatusException((e instanceof java.net.http.HttpTimeoutException || e instanceof java.util.concurrent.TimeoutException) ? HttpStatus.GATEWAY_TIMEOUT : HttpStatus.BAD_GATEWAY,"Analyse indisponible ou réponse invalide. Vous pouvez réessayer.");
        } finally {try {if(claimed && !completed)reports.fail(id,attempt);} finally {slots.release();}}
    }
}
