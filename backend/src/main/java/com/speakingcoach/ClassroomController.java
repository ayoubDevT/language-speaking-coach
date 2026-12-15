package com.speakingcoach;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;
import java.security.Principal;
import java.util.*;

@RestController
@RequestMapping("/api")
public class ClassroomController {
 public record NewClass(@NotBlank @Size(max=100) String name) {}
 public record Join(@NotBlank @Size(max=30) String code) {}
 public record Assignment(@Positive long exerciseId) {}
 public record NewExercise(@NotBlank @Pattern(regexp="fr|en") String language,@NotBlank @Pattern(regexp="READING|QUESTION|PRESENTATION") String type,@NotBlank @Pattern(regexp="A1|A2|B1|B2|C1|C2") String level,@NotBlank @Size(max=150) String title,@NotBlank @Size(max=2000) String instruction,@Size(max=10000) String referenceText) {}
 public record StudentClass(ClassroomRepository.Classroom classroom,List<CoachController.Exercise> exercises) {}
 public record StudentResult(long id,String name,String email,int sessionCount,ProgressService.Progress progress) {}
 public record Dashboard(ClassroomRepository.Classroom classroom,List<CoachController.Exercise> exercises,List<StudentResult> students,int sessionCount,ProgressService.Progress progress) {}
 private final ClassroomRepository classes;private final AccountRepository accounts;private final ExerciseRepository exercises;private final ProgressService progress;
 public ClassroomController(ClassroomRepository classes,AccountRepository accounts,ExerciseRepository exercises,ProgressService progress){this.classes=classes;this.accounts=accounts;this.exercises=exercises;this.progress=progress;}
 private long userId(Principal user){return accounts.findByEmail(user.getName()).orElseThrow().id();}
 private ClassroomRepository.Classroom owned(long id,Principal user){return classes.owned(id,userId(user)).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));}
 @GetMapping("/teacher/classes") public List<ClassroomRepository.Classroom> list(Principal user){return classes.owned(userId(user));}
 @PostMapping("/teacher/classes") @ResponseStatus(HttpStatus.CREATED) public ClassroomRepository.Classroom create(Principal user,@Valid @RequestBody NewClass input){return classes.create(userId(user),input.name().strip());}
 @GetMapping("/teacher/classes/{id}") public Dashboard dashboard(Principal user,@PathVariable long id,@RequestParam(defaultValue="N8N") String source,@RequestParam(defaultValue="all") String language){
  var classroom=owned(id,user);ProgressService.validate(source,language);var outcomes=progress.classroom(id);
  var students=classes.members(id).stream().map(member->{var sessions=outcomes.stream().filter(s->s.studentId()==member.id()).toList();return new StudentResult(member.id(),member.name(),member.email(),sessions.size(),progress.summarize(sessions,source,language));}).toList();
  return new Dashboard(classroom,classes.exercises(id),students,outcomes.size(),progress.summarize(outcomes,source,language));
 }
 @GetMapping("/teacher/classes/{id}/students/{student}") public ProgressService.Progress detail(Principal user,@PathVariable long id,@PathVariable long student,@RequestParam(defaultValue="N8N") String source,@RequestParam(defaultValue="all") String language){
  owned(id,user);if(!classes.isMember(id,student))throw new ResponseStatusException(HttpStatus.NOT_FOUND);
  return progress.summarize(progress.classroom(id).stream().filter(s->s.studentId()==student).toList(),source,language);
 }
 @GetMapping("/teacher/classes/{id}/students/{student}/reports/{session}") public AnalysisModels.Report report(Principal user,@PathVariable long id,@PathVariable long student,@PathVariable long session){owned(id,user);return progress.teacherReport(id,student,session);}
 @PostMapping("/teacher/classes/{id}/assignments") @ResponseStatus(HttpStatus.NO_CONTENT) public void assign(Principal user,@PathVariable long id,@Valid @RequestBody Assignment input){owned(id,user);if(!exercises.canAssign(input.exerciseId(),userId(user)))throw new ResponseStatusException(HttpStatus.NOT_FOUND);classes.assign(id,input.exerciseId());}
 @DeleteMapping("/teacher/classes/{id}/assignments/{exercise}") @ResponseStatus(HttpStatus.NO_CONTENT) public void unassign(Principal user,@PathVariable long id,@PathVariable long exercise){owned(id,user);classes.unassign(id,exercise);}
 @PostMapping("/teacher/classes/{id}/exercises") @ResponseStatus(HttpStatus.CREATED) @Transactional public CoachController.Exercise createExercise(Principal user,@PathVariable long id,@Valid @RequestBody NewExercise input){
  owned(id,user);if(input.type().equals("READING") && (input.referenceText()==null || input.referenceText().isBlank()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Texte de lecture requis.");
  var exercise=exercises.create(userId(user),input);classes.assign(id,exercise.id());return exercise;
 }
 @DeleteMapping("/teacher/classes/{id}/students/{student}") @ResponseStatus(HttpStatus.NO_CONTENT) public void remove(Principal user,@PathVariable long id,@PathVariable long student){owned(id,user);classes.leave(id,student);}
 @GetMapping("/classes") public List<StudentClass> myClasses(Principal user){return classes.enrolled(userId(user)).stream().map(c->new StudentClass(c,classes.exercises(c.id()))).toList();}
 @PostMapping("/classes/join") @ResponseStatus(HttpStatus.NO_CONTENT) public void join(Principal user,@Valid @RequestBody Join input){var classroom=classes.byCode(input.code().strip().toUpperCase(Locale.ROOT)).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Code de classe inconnu."));classes.join(classroom.id(),userId(user));}
 @DeleteMapping("/classes/{id}/membership") @ResponseStatus(HttpStatus.NO_CONTENT) public void leave(Principal user,@PathVariable long id){classes.leave(id,userId(user));}
 @GetMapping("/progress") public ProgressService.Progress personal(Principal user,@RequestParam(defaultValue="N8N") String source,@RequestParam(defaultValue="all") String language){return progress.summarize(progress.personal(userId(user)),source,language);}
}
