package com.speakingcoach;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class FluencyServiceTest {
 final FluencyService service = new FluencyService();
 @Test void countsPausesFillersAndRepetitions() {
  var result = service.evaluate(List.of(new FluencyService.Word("euh",0,.4), new FluencyService.Word("bonjour",1,1.5),new FluencyService.Word("bonjour",2,2.5)),3);
  assertEquals(60,result.wordsPerMinute()); assertEquals(1,result.pauses()); assertEquals(.6,result.pauseSeconds(),.0001); assertEquals(2,result.hesitations());
 }
 @Test void emptyTranscriptHasZeroScore() { assertEquals(0,service.evaluate(List.of(),2).fluencyScore()); }
 @Test void rejectsInvalidDuration() { assertThrows(IllegalArgumentException.class,()->service.evaluate(List.of(),181)); }
 @Test void rejectsOverlappingTimestamps() { assertThrows(IllegalArgumentException.class,()->service.evaluate(List.of(new FluencyService.Word("a",0,1),new FluencyService.Word("b",.5,2)),3)); }
}
