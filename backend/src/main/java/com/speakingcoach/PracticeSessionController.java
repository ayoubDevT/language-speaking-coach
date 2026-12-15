package com.speakingcoach;
import java.util.List;
import java.security.Principal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
@RestController
@RequestMapping("/api/sessions")
public class PracticeSessionController {
 public record CreateSession(@Positive long exerciseId,@DecimalMin(value="0",inclusive=false) @DecimalMax("180") double duration,@AssertTrue boolean consent,Long classId) {}
 private final PracticeSessionRepository sessions; private final AccountRepository accounts; private final ExerciseRepository exercises; private final ClassroomRepository classes;
 public PracticeSessionController(PracticeSessionRepository sessions,AccountRepository accounts,ExerciseRepository exercises,ClassroomRepository classes) {this.classes=classes;this.sessions=sessions;this.accounts=accounts;this.exercises=exercises;}
 private long studentId(Principal principal) {return accounts.findByEmail(principal.getName()).orElseThrow().id();}
 @GetMapping public List<PracticeSessionRepository.Session> list(Principal user) {return sessions.list(studentId(user));}
 @GetMapping("/{id}") public PracticeSessionRepository.Session get(Principal user,@PathVariable long id) {return sessions.find(studentId(user),id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));}
 @PostMapping @ResponseStatus(HttpStatus.CREATED)
 public PracticeSessionRepository.Session create(Principal user,@Valid @RequestBody CreateSession input) {
  if(!Double.isFinite(input.duration()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
  long student=studentId(user);
  if(input.classId()==null) {if(!exercises.isPublic(input.exerciseId()))throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Exercice introuvable.");}
  else if(!classes.isMember(input.classId(),student) || !classes.assigned(input.classId(),input.exerciseId()))throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Exercice de classe introuvable.");
  return sessions.create(student,input.exerciseId(),input.duration(),input.classId());
 }
}
