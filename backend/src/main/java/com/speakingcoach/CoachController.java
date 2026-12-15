package com.speakingcoach;
import java.util.List;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api")
public class CoachController {
 private final FluencyService fluency;
 private final ExerciseRepository exercises;
 public CoachController(FluencyService fluency, ExerciseRepository exercises) { this.fluency = fluency; this.exercises = exercises; }
 public record Exercise(long id, String language, String type, String level, String title, String instruction, String referenceText) {}
 public record Analysis(List<FluencyService.Word> words, double duration) {}
 @GetMapping("/health") public java.util.Map<String,String> health() { return java.util.Map.of("status", "UP"); }
 @GetMapping("/exercises") public List<Exercise> exercises() {
  return exercises.findAll();
 }
 @PostMapping("/fluency") public FluencyService.Metrics analyze(@RequestBody Analysis input) { return fluency.evaluate(input.words(), input.duration()); }
 @ExceptionHandler(IllegalArgumentException.class)
 @ResponseStatus(org.springframework.http.HttpStatus.BAD_REQUEST)
 public java.util.Map<String,String> invalid(IllegalArgumentException e) { return java.util.Map.of("message", e.getMessage()); }
}
