package com.speakingcoach;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class ReportCalculatorTest {
 final ReportCalculator calculator=new ReportCalculator(new FluencyService());
 final CoachController.Exercise reading=new CoachController.Exercise(1,"fr","READING","A2","Titre","Lire","Bonjour le monde");
 AnalysisModels.ProviderResult result(String text,Double confidence){return new AnalysisModels.ProviderResult(3,text,List.of(new FluencyService.Word("Bonjour",0,.5),new FluencyService.Word("monde",1,2)),confidence,List.of(),List.of("Pratiquer"));}
 @Test void readingCombinesAlignmentAndConfidence(){var report=calculator.calculate(1,"N8N",reading,result("Bonjour monde",.9));assertEquals(74,report.pronunciationScore());assertEquals(List.of("le"),report.wordsToPractice());}
 @Test void freeSpeechWithoutConfidenceHasNoPronunciationScore(){var exercise=new CoachController.Exercise(2,"en","QUESTION","B1","Q","Speak",null);assertNull(calculator.calculate(1,"N8N",exercise,result("Hello world",null)).pronunciationScore());}
 @Test void rejectsEmptySpeechAndInvalidTimestamps(){assertThrows(IllegalArgumentException.class,()->calculator.calculate(1,"N8N",reading,result("",.9)));assertThrows(IllegalArgumentException.class,()->calculator.calculate(1,"N8N",reading,result("hello",Double.NaN)));}
 @Test void demoIsExplicitlyIdentified()throws Exception{var provider=new N8nSpeechProvider(new com.fasterxml.jackson.databind.ObjectMapper(),"demo","","");var report=calculator.calculate(1,"DEMO",reading,provider.analyze(null,reading,null));assertEquals("DEMO",report.source());assertFalse(report.advice().isEmpty());}
}
