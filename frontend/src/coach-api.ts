import { Injectable, inject } from "@angular/core";
import { HttpClient, HttpHeaders } from "@angular/common/http";
import { switchMap } from "rxjs";
export interface Profile {
  id: number;
  name: string;
  email: string;
  role: "STUDENT" | "TEACHER";
}
export interface PracticeSession {
  id: number;
  exerciseId: number;
  title: string;
  language: string;
  duration: number;
  consentAt: string;
  createdAt: string;
  analysisStatus: string;
  classId: number | null;
}
export interface CoachingHistory {
  source: "N8N";
  scope: "PERSONAL" | "CLASSROOM";
  language: string;
  exerciseType: string;
  level: string;
  sessionCount: number;
  averageFluencyScore: number | null;
  averagePronunciationScore: number | null;
  averageWordsPerMinute: number | null;
  averagePausesPerMinute: number | null;
  averageHesitationsPerMinute: number | null;
  fluencyChange: number | null;
}
export interface OralCoachResult {
  ok: boolean;
  attempt_ref: string | null;
  transcript: string;
  scores: {
    pronunciation: number | null;
    accuracy: number | null;
    fluency: number;
    prosody: number | null;
    completeness: number | null;
  };
  fluency_metrics: {
    words_per_minute: number;
    pauses: number;
    long_pauses: number;
    hesitations: number;
    speech_seconds: number;
  };
  weak_words: { word: string; score: number; error: string | null; weak_phonemes: string[] }[];
  feedback: {
    summary: string;
    strengths: string[];
    corrections: { issue: string; example: string | null; tip: string }[];
    fluency_advice: string;
    next_exercise: string;
  };
}
export interface AnalysisReport {
  sessionId: number;
  source: "DEMO" | "N8N";
  duration: number;
  transcript: string;
  words: { text: string; start: number; end: number }[];
  confidence: number | null;
  metrics: {
    wordsPerMinute: number;
    pauses: number;
    pauseSeconds: number | null;
    hesitations: number;
    fluencyScore: number;
  };
  pronunciationScore: number | null;
  wordsToPractice: string[];
  corrections: string[];
  advice: string[];
  history?: CoachingHistory | null;
  oralCoach?: OralCoachResult | null;
}
export interface Exercise {
  id: number;
  language: string;
  type: string;
  level: string;
  title: string;
  instruction: string;
  referenceText: string | null;
}
export interface Classroom {
  id: number;
  name: string;
  teacherName: string;
  inviteCode: string | null;
  studentCount: number;
}
export interface StudentClass {
  classroom: Classroom;
  exercises: Exercise[];
}
export interface ProgressPoint {
  sessionId: number;
  date: string;
  exerciseId: number;
  title: string;
  language: string;
  source: string;
  fluencyScore: number;
  pronunciationScore: number | null;
  wordsPerMinute: number;
}
export interface Progress {
  source: string;
  language: string;
  points: ProgressPoint[];
  averageFluency: number | null;
  averagePronunciation: number | null;
  fluencyChange: number | null;
}
export interface StudentResult {
  id: number;
  name: string;
  email: string;
  sessionCount: number;
  progress: Progress;
}
export interface Dashboard {
  classroom: Classroom;
  exercises: Exercise[];
  students: StudentResult[];
  sessionCount: number;
  progress: Progress;
}
@Injectable({ providedIn: "root" })
export class CoachApi {
  private http = inject(HttpClient);
  me() {
    return this.http.get<Profile>("/api/auth/me");
  }
  sessions() {
    return this.http.get<PracticeSession[]>("/api/sessions");
  }
  config() {
    return this.http.get<{ mode: string; workflow?: string }>("/api/analysis/config");
  }
  report(id: number) {
    return this.http.get<{ status: string; report: AnalysisReport | null }>(
      `/api/sessions/${id}/analysis`,
    );
  }
  get<T>(path: string) {
    return this.http.get<T>(path);
  }
  remove(path: string) {
    return this.http
      .get<{ token: string; headerName: string }>("/api/auth/csrf")
      .pipe(
        switchMap((csrf) =>
          this.http.delete<void>(path, {
            headers: new HttpHeaders({ [csrf.headerName]: csrf.token }),
          }),
        ),
      );
  }
  post<T>(path: string, body: unknown) {
    return this.http
      .get<{ token: string; headerName: string }>("/api/auth/csrf")
      .pipe(
        switchMap((csrf) =>
          this.http.post<T>(path, body, {
            headers: new HttpHeaders({ [csrf.headerName]: csrf.token }),
          }),
        ),
      );
  }
}
