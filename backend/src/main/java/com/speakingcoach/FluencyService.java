package com.speakingcoach;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
@Service
public class FluencyService {
 public record Word(String text, double start, double end) {}
 public record Metrics(double wordsPerMinute, int pauses, Double pauseSeconds, int hesitations, int fluencyScore) {
  public Metrics(double wordsPerMinute,int pauses,double pauseSeconds,int hesitations,int fluencyScore) {
   this(wordsPerMinute,pauses,Double.valueOf(pauseSeconds),hesitations,fluencyScore);
  }
 }
 public Metrics evaluate(List<Word> words, double duration) {
  if (!Double.isFinite(duration) || duration <= 0 || duration > 180 || words == null)
   throw new IllegalArgumentException("La durée doit être comprise entre 0 et 180 secondes.");
  int pauses = 0, hesitations = 0; double silence = 0, previousEnd = 0; String previous = "";
  for (int i = 0; i < words.size(); i++) {
   Word w = words.get(i);
   if (w == null || w.text() == null || w.text().isBlank() || !Double.isFinite(w.start()) || !Double.isFinite(w.end()) || w.start() < previousEnd || w.end() < w.start() || w.end() > duration)
    throw new IllegalArgumentException("Horodatages invalides ou mots non ordonnés.");
   double gap = w.start() - previousEnd;
   if (i > 0 && gap > .5) { pauses++; silence += gap; }
   String text = w.text().toLowerCase(java.util.Locale.ROOT).replaceAll("[^\\p{L}]", "");
   if (Set.of("euh", "um", "uh").contains(text) || (!text.isEmpty() && text.equals(previous))) hesitations++;
   previous = text; previousEnd = w.end();
  }
  double rate = words.size() * 60.0 / duration;
  double pace = Math.max(0, 100 - Math.abs(rate - 130) * .8);
  int score = words.isEmpty() ? 0 : (int)Math.round(Math.max(0, Math.min(100, .5 * pace + .3 * Math.max(0, 100 - silence / duration * 200) + .2 * Math.max(0, 100 - hesitations * 100.0 / words.size()))));
  return new Metrics(rate, pauses, silence, hesitations, score);
 }
}
