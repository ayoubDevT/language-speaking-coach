package com.speakingcoach;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
public class CoachingHistoryService {
    private final JdbcTemplate db;
    private final ObjectMapper json;
    public CoachingHistoryService(JdbcTemplate db,ObjectMapper json) {this.db=db;this.json=json;}

    public AnalysisModels.HistorySummary summarize(long student,PracticeSessionRepository.Session current,CoachController.Exercise exercise) {
        boolean classroom=current.classId()!=null;
        String query="SELECT s.report_json FROM practice_session s JOIN exercise e ON e.id=s.exercise_id ";
        if(classroom)query+="JOIN enrollment m ON m.class_id=s.class_id AND m.student_id=s.student_id ";
        query+="WHERE s.student_id=? AND s.id<>? AND s.analysis_status='COMPLETED' AND s.report_json IS NOT NULL AND e.language=? AND e.type=? AND e.level=? ";
        var params=new ArrayList<Object>(List.of(student,current.id(),exercise.language(),exercise.type(),exercise.level()));
        if(classroom) {query+="AND s.class_id=? AND s.created_at>=m.joined_at ";params.add(current.classId());}
        else query+="AND s.class_id IS NULL ";
        query+="ORDER BY s.created_at DESC,s.id DESC LIMIT 100";
        var candidates=db.query(query,(rs,n)->rs.getString(1),params.toArray());
        var reports=new ArrayList<AnalysisModels.Report>();
        for(String stored:candidates) {
            try {
                var report=json.readValue(stored,AnalysisModels.Report.class);
                if(usable(report))reports.add(report);
                if(reports.size()==5)break;
            } catch(java.io.IOException ignored) { /* An unreadable old report must not prevent a new analysis. */ }
        }
        int count=reports.size();
        Double pronunciation=reports.stream().map(AnalysisModels.Report::pronunciationScore).filter(Objects::nonNull)
            .mapToInt(Integer::intValue).average().stream().boxed().findFirst().map(CoachingHistoryService::round).orElse(null);
        return new AnalysisModels.HistorySummary("N8N",classroom?"CLASSROOM":"PERSONAL",exercise.language(),exercise.type(),exercise.level(),count,
            average(reports,r->r.metrics().fluencyScore()),pronunciation,
            average(reports,r->r.metrics().wordsPerMinute()),average(reports,r->r.metrics().pauses()*60.0/r.duration()),
            average(reports,r->r.metrics().hesitations()*60.0/r.duration()),
            count<2?null:reports.getFirst().metrics().fluencyScore()-reports.getLast().metrics().fluencyScore());
    }
    private static boolean usable(AnalysisModels.Report r) {
        if(r==null || !"N8N".equals(r.source()) || r.metrics()==null || !Double.isFinite(r.duration()) || r.duration()<=0 || r.duration()>180)return false;
        var m=r.metrics();
        return m.fluencyScore()>=0 && m.fluencyScore()<=100 && m.pauses()>=0 && m.hesitations()>=0
            && Double.isFinite(m.wordsPerMinute()*10) && m.wordsPerMinute()>=0
            && Double.isFinite(m.pauses()*600.0/r.duration()) && Double.isFinite(m.hesitations()*600.0/r.duration())
            && (r.pronunciationScore()==null || (r.pronunciationScore()>=0 && r.pronunciationScore()<=100));
    }
    private static Double average(List<AnalysisModels.Report> reports,java.util.function.ToDoubleFunction<AnalysisModels.Report> value) {
        return reports.isEmpty()?null:round(reports.stream().mapToDouble(value).average().orElseThrow());
    }
    private static double round(double value) {return Math.rint(value*10)/10;}
}
