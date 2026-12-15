package com.speakingcoach;

import java.util.List;

public final class AnalysisModels {
    private AnalysisModels() {}
    public record ProviderResult(double duration, String transcript, List<FluencyService.Word> words,
                                 Double confidence, List<String> corrections, List<String> advice, OralCoachResult oralCoach) {
        public ProviderResult(double duration,String transcript,List<FluencyService.Word> words,Double confidence,List<String> corrections,List<String> advice) {
            this(duration,transcript,words,confidence,corrections,advice,null);
        }
    }
    public record Submission(long studentId, String studentName, Long classId) {}
    public record HistorySummary(String source, String scope, String language, String exerciseType, String level,
                                 int sessionCount, Double averageFluencyScore, Double averagePronunciationScore,
                                 Double averageWordsPerMinute, Double averagePausesPerMinute,
                                 Double averageHesitationsPerMinute, Integer fluencyChange) {}
    public record Report(long sessionId, String source, double duration, String transcript,
                         List<FluencyService.Word> words, Double confidence, FluencyService.Metrics metrics,
                         Integer pronunciationScore, List<String> wordsToPractice,
                         List<String> corrections, List<String> advice, HistorySummary history, OralCoachResult oralCoach) {
        public Report(long sessionId,String source,double duration,String transcript,List<FluencyService.Word> words,Double confidence,
                      FluencyService.Metrics metrics,Integer pronunciationScore,List<String> wordsToPractice,List<String> corrections,List<String> advice,HistorySummary history) {
            this(sessionId,source,duration,transcript,words,confidence,metrics,pronunciationScore,wordsToPractice,corrections,advice,history,null);
        }
    }
    public record State(String status, Report report) {}
}
