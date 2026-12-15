package com.speakingcoach;

import org.springframework.stereotype.Service;
import java.util.*;

@Service
public class ReportCalculator {
    private final FluencyService fluency;
    public ReportCalculator(FluencyService fluency) { this.fluency=fluency; }
    public AnalysisModels.Report calculate(long id, String source, CoachController.Exercise exercise, AnalysisModels.ProviderResult result) {
        return calculate(id,source,exercise,result,null);
    }
    public AnalysisModels.Report calculate(long id, String source, CoachController.Exercise exercise, AnalysisModels.ProviderResult result, AnalysisModels.HistorySummary history) {
        if(result!=null && result.oralCoach()!=null) {
            var oral=result.oralCoach();oral.validate();
            var m=oral.fluencyMetrics();
            var metrics=new FluencyService.Metrics(m.wordsPerMinute().doubleValue(),m.pauses().intValue(),(Double)null,m.hesitations().intValue(),(int)Math.round(oral.scores().fluency()));
            Integer pronunciation=oral.scores().pronunciation()==null?null:(int)Math.round(oral.scores().pronunciation());
            return new AnalysisModels.Report(id,source,m.speechSeconds(),oral.transcript(),List.of(),null,metrics,pronunciation,
                oral.weakWords().stream().map(OralCoachResult.WeakWord::word).distinct().toList(),result.corrections(),result.advice(),history,oral);
        }
        if(result==null || result.transcript()==null || result.transcript().isBlank() || result.transcript().length()>30000 || result.words()==null || result.words().isEmpty() || result.words().size()>3000)
            throw new IllegalArgumentException("Transcription absente ou trop longue");
        validateText(result.corrections()); validateText(result.advice());
        if(result.confidence()!=null && (!Double.isFinite(result.confidence()) || result.confidence()<0 || result.confidence()>1)) throw new IllegalArgumentException("Confiance invalide");
        if(result.words().stream().anyMatch(w->w==null || w.text()==null || w.text().length()>100))throw new IllegalArgumentException("Mot invalide");
        var metrics=fluency.evaluate(result.words(),result.duration());
        Integer pronunciation=result.confidence()==null ? null : (int)Math.round(result.confidence()*100);
        List<String> practice=new ArrayList<>();
        if(exercise.type().equals("READING")) {
            List<String> expected=tokens(exercise.referenceText());
            List<String> actual=tokens(result.transcript());
            if(expected.isEmpty() || actual.isEmpty())throw new IllegalArgumentException("Texte de lecture invalide");
            int[] previous=new int[actual.size()+1];for(int k=0;k<previous.length;k++)previous[k]=k;
            for(int i=1;i<=expected.size();i++) {
                int[] next=new int[actual.size()+1];next[0]=i;
                for(int k=1;k<=actual.size();k++)next[k]=Math.min(Math.min(next[k-1]+1,previous[k]+1),previous[k-1]+(expected.get(i-1).equals(actual.get(k-1))?0:1));
                previous=next;
            }
            double accuracy=Math.max(0,1-previous[actual.size()]/(double)expected.size());
            pronunciation=(int)Math.round(result.confidence()==null ? accuracy*100 : accuracy*70+result.confidence()*30);
            var remaining=new ArrayList<>(actual);
            for(String word:expected)if(!remaining.remove(word) && !practice.contains(word))practice.add(word);
        }
        return new AnalysisModels.Report(id,source,result.duration(),result.transcript(),result.words(),result.confidence(),metrics,pronunciation,practice,result.corrections(),result.advice(),source.equals("N8N")?history:null);
    }
    private static List<String> tokens(String text) {
        return Arrays.stream(text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+" )).filter(s->!s.isBlank()).limit(3000).toList();
    }
    private static void validateText(List<String> values) {
        if(values==null || values.size()>20 || values.stream().anyMatch(s->s==null || s.isBlank() || s.length()>2000))throw new IllegalArgumentException("Conseils invalides");
    }
}
