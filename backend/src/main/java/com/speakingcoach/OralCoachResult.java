package com.speakingcoach;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/** The oral-coach contract contains provider scores, not word timestamps or confidence. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record OralCoachResult(Boolean ok, @JsonProperty("attempt_ref") String attemptRef, String transcript,
                              Scores scores, @JsonProperty("fluency_metrics") Metrics fluencyMetrics,
                              @JsonProperty("weak_words") List<WeakWord> weakWords, Feedback feedback) {
    public record Scores(Double pronunciation, Double accuracy, Double fluency, Double prosody, Double completeness) {}
    public record Metrics(@JsonProperty("words_per_minute") Double wordsPerMinute, Integer pauses,
                          @JsonProperty("long_pauses") Integer longPauses, Integer hesitations,
                          @JsonProperty("speech_seconds") Double speechSeconds) {}
    public record WeakWord(String word, Double score, String error, @JsonProperty("weak_phonemes") List<String> weakPhonemes) {}
    public record Correction(String issue, String example, String tip) {}
    public record Feedback(String summary, List<String> strengths, List<Correction> corrections,
                           @JsonProperty("fluency_advice") String fluencyAdvice, @JsonProperty("next_exercise") String nextExercise) {}

    public void validate() {
        require(Boolean.TRUE.equals(ok), "Analyse refusée par le workflow");
        text(transcript,30000);optionalText(attemptRef,200);
        require(scores!=null && scores.fluency()!=null,"Scores absents");
        for(Double score:new Double[]{scores.pronunciation(),scores.accuracy(),scores.fluency(),scores.prosody(),scores.completeness()})
            require(score==null || Double.isFinite(score) && score>=0 && score<=100,"Score invalide");
        require(fluencyMetrics!=null,"Mesures absentes");
        var m=fluencyMetrics;
        require(m.speechSeconds()!=null && Double.isFinite(m.speechSeconds()) && m.speechSeconds()>0 && m.speechSeconds()<=180,"Durée invalide");
        require(m.wordsPerMinute()!=null && Double.isFinite(m.wordsPerMinute()) && m.wordsPerMinute()>=0 && m.wordsPerMinute()<=1000,"Débit invalide");
        for(Integer count:new Integer[]{m.pauses(),m.longPauses(),m.hesitations()})require(count!=null && count>=0 && count<=10000,"Compteur invalide");
        require(m.longPauses()<=m.pauses(),"Pauses longues invalides");
        require(weakWords!=null && weakWords.size()<=3000,"Mots invalides");
        for(var word:weakWords) {
            require(word!=null,"Mot absent");text(word.word(),100);optionalText(word.error(),200);
            require(word.score()!=null && Double.isFinite(word.score()) && word.score()>=0 && word.score()<=100,"Score de mot invalide");
            require(word.weakPhonemes()!=null && word.weakPhonemes().size()<=100,"Phonèmes invalides");
            for(String phoneme:word.weakPhonemes()) {require(phoneme!=null && phoneme.length()<=100,"Phonème invalide");}
        }
        require(feedback!=null,"Conseils absents");text(feedback.summary(),4000);
        require(feedback.strengths()!=null && feedback.strengths().size()<=20,"Points forts invalides");
        feedback.strengths().forEach(s->text(s,2000));
        require(feedback.corrections()!=null && feedback.corrections().size()<=20,"Corrections invalides");
        for(var correction:feedback.corrections()) {
            require(correction!=null,"Correction absente");text(correction.issue(),2000);optionalText(correction.example(),4000);text(correction.tip(),4000);
        }
        text(feedback.fluencyAdvice(),4000);text(feedback.nextExercise(),4000);
    }
    private static void text(String value,int limit) {require(value!=null && !value.isBlank() && value.length()<=limit,"Texte invalide");}
    private static void optionalText(String value,int limit) {require(value==null || value.length()<=limit,"Texte trop long");}
    private static void require(boolean condition,String message) {if(!condition)throw new IllegalArgumentException(message);}
}
