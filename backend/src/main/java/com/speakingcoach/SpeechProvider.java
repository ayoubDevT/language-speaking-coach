package com.speakingcoach;

import org.springframework.web.multipart.MultipartFile;

public interface SpeechProvider {
    AnalysisModels.ProviderResult analyze(MultipartFile audio, CoachController.Exercise exercise, AnalysisModels.HistorySummary history) throws Exception;
    default AnalysisModels.ProviderResult analyze(MultipartFile audio, CoachController.Exercise exercise, AnalysisModels.HistorySummary history, AnalysisModels.Submission submission) throws Exception {
        return analyze(audio,exercise,history);
    }
    default String workflow() {return "standard";}
    String mode();
}
