import { from, of, switchMap, tap } from "rxjs";
import { toSpeechWav } from "./audio-wav";
import {
  Component,
  OnDestroy,
  computed,
  inject,
  signal,
  LOCALE_ID,
} from "@angular/core";
import { FormsModule } from "@angular/forms";
import { Icon } from "./icon";
import { ReportView } from "./report-view";
import { ConfirmDialog, Confirmation } from "./confirm-dialog";
import { SchoolPanel, ClassChoice } from "./school-panel";
import { DatePipe, registerLocaleData } from "@angular/common";
import localeFr from "@angular/common/locales/fr";
registerLocaleData(localeFr);
import {
  CoachApi,
  Profile,
  PracticeSession,
  AnalysisReport,
} from "./coach-api";
import { bootstrapApplication } from "@angular/platform-browser";
import { HttpClient, provideHttpClient } from "@angular/common/http";
interface Exercise {
  id: number;
  language: string;
  type: string;
  level: string;
  title: string;
  instruction: string;
  referenceText: string | null;
}
type View = "practice" | "history" | "progress" | "school" | "report" | "guide";
@Component({
  selector: "app-root",
  standalone: true,
  imports: [
    FormsModule,
    DatePipe,
    SchoolPanel,
    Icon,
    ReportView,
    ConfirmDialog,
  ],
  templateUrl: "./app.component.html",
})
class App implements OnDestroy {
  private api = inject(CoachApi);
  activeView = signal<View>("practice");
  mobileMenu = signal(false);
  showPassword = signal(false);
  confirmation = signal<Confirmation | null>(null);
  navigationMessage = signal("");
  historyLoading = signal(false);
  exercisesLoading = signal(true);
  reportLoading = signal(false);
  exerciseType = signal("all");
  historyLanguage = signal("all");
  historyStatus = signal("all");
  isBusy = computed(
    () =>
      this.recording() || this.starting() || this.finalizing() || this.saving(),
  );
  filteredExercises = computed(() =>
    this.exercises().filter(
      (e) =>
        e.language === this.language() &&
        (this.exerciseType() === "all" || e.type === this.exerciseType()),
    ),
  );
  filteredHistory = computed(() =>
    this.history().filter(
      (s) =>
        (this.historyLanguage() === "all" ||
          s.language === this.historyLanguage()) &&
        (this.historyStatus() === "all" ||
          s.analysisStatus === this.historyStatus()),
    ),
  );
  analyzedCount = computed(
    () => this.history().filter((s) => s.analysisStatus === "COMPLETED").length,
  );
  practicedMinutes = computed(() =>
    (this.history().reduce((sum, s) => sum + s.duration, 0) / 60).toFixed(1),
  );
  viewLabels: Record<View, string> = {
    practice: "Entraînement",
    history: "Mes sessions",
    progress: "Ma progression",
    school: "Mes classes",
    report: "Rapport de session",
    guide: "Bien démarrer",
  };
  studentNavigation: { id: View; label: string; icon: string }[] = [
    { id: "practice", label: "S’entraîner", icon: "grid" },
    { id: "history", label: "Mes sessions", icon: "history" },
    { id: "progress", label: "Ma progression", icon: "chart" },
    { id: "school", label: "Mes classes", icon: "people" },
  ];
  teacherNavigation: { id: View; label: string; icon: string }[] = [
    { id: "school", label: "Tableau de bord", icon: "grid" },
  ];
  private routeListener = () => this.readRoute();
  private resizeListener = () => {
    if (window.innerWidth > 1000) this.mobileMenu.set(false);
  };
  private menuKeyboard = (event: KeyboardEvent) => {
    if (!this.mobileMenu()) return;
    if (event.key === "Escape") {
      event.preventDefault();
      this.toggleMenu(false);
      return;
    }
    if (event.key === "Tab") {
      const nodes = Array.from(
        document.querySelectorAll<HTMLElement>(
          ".sidebar button:not(:disabled), .sidebar a",
        ),
      ).filter((e) => e.getClientRects().length > 0);
      const first = nodes[0],
        last = nodes.at(-1);
      if (event.shiftKey && document.activeElement === first) {
        event.preventDefault();
        last?.focus();
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault();
        first?.focus();
      }
    }
  };
  toggleMenu(open = !this.mobileMenu()) {
    this.mobileMenu.set(open);
    requestAnimationFrame(() =>
      document
        .querySelector<HTMLElement>(
          open ? ".sidebar-close" : ".mobile-menu-button",
        )
        ?.focus(),
    );
  }
  focusWorkspace() {
    document.getElementById("workspace")?.focus();
  }

  private destroyed = false;
  resetHistoryFilters() {
    this.historyLanguage.set("all");
    this.historyStatus.set("all");
  }
  clock(value: number) {
    return `${Math.floor(value / 60)
      .toString()
      .padStart(2, "0")}:${(value % 60).toString().padStart(2, "0")}`;
  }
  initials(name: string) {
    return name
      .trim()
      .split(/\s+/)
      .slice(0, 2)
      .map((s) => s[0])
      .join("")
      .toUpperCase();
  }
  statusLabel(status: string) {
    return (
      (
        {
          NOT_STARTED: "À analyser",
          PROCESSING: "En cours",
          COMPLETED: "Rapport prêt",
          FAILED: "Analyse échouée",
        } as Record<string, string>
      )[status] || "Session sauvegardée"
    );
  }
  typeIcon(type: string) {
    return (
      (
        {
          READING: "book",
          QUESTION: "chat",
          PRESENTATION: "presentation",
        } as Record<string, string>
      )[type] || "mic"
    );
  }
  navigate(view: View, replace = false) {
    if (this.isBusy()) {
      this.navigationMessage.set(
        "Terminez l’enregistrement ou l’analyse avant de changer d’espace.",
      );
      return;
    }
    if (
      this.profile()?.role === "TEACHER" &&
      !["school", "guide"].includes(view)
    )
      view = "school";
    this.activeView.set(view);
    this.mobileMenu.set(false);
    this.navigationMessage.set("");
    if (window.location.hash !== "#" + view)
      window.history[replace ? "replaceState" : "pushState"](
        null,
        "",
        "#" + view,
      );
    requestAnimationFrame(() => {
      document.getElementById("workspace")?.focus({ preventScroll: true });
      window.scrollTo({ top: 0, behavior: "instant" });
    });
  }
  private readRoute() {
    if (!this.profile() || window.location.hash === "#workspace") return;
    const candidate = window.location.hash.slice(1) as View;
    if (this.isBusy()) {
      window.history.replaceState(null, "", "#" + this.activeView());
      return;
    }
    const allowed = [
      "practice",
      "history",
      "progress",
      "school",
      "report",
      "guide",
    ];
    this.navigate(
      allowed.includes(candidate) &&
        (candidate !== "report" || this.report() || this.reportLoading())
        ? candidate
        : this.profile()?.role === "TEACHER"
          ? "school"
          : "practice",
      true,
    );
  }
  private initializeSpace(user: Profile) {
    this.profile.set(user);
    this.readRoute();
    this.loadConfig();
    this.loadHistory();
  }
  acceptConfirmation() {
    const request = this.confirmation();
    this.confirmation.set(null);
    request?.action();
  }
  private confirmDiscard(action: () => void) {
    if (this.audioBlob) {
      this.confirmation.set({
        title: "Quitter cet enregistrement ?",
        message:
          "L’audio local sera supprimé. Vos sessions et rapports déjà sauvegardés resteront dans votre historique.",
        label: "Continuer",
        action,
      });
    } else action();
  }
  resetExercise() {
    if (this.isBusy()) return;
    this.confirmDiscard(() => {
      this.clear();
      this.error.set("");
      this.selected.set(null);
      this.selectedClass.set(null);
    });
  }
  retryExercises() {
    this.exercisesLoading.set(true);
    this.error.set("");
    this.http.get<Exercise[]>("/api/exercises").subscribe({
      next: (data) => {
        this.exercises.set(data);
        this.exercisesLoading.set(false);
      },
      error: () => {
        this.exercisesLoading.set(false);
        this.error.set(
          "Les exercices n’ont pas pu être chargés. Vérifiez votre connexion et réessayez.",
        );
      },
    });
  }

  schoolRevision = signal(0);
  selectedClass = signal<{ id: number; name: string } | null>(null);
  selectClassExercise(choice: ClassChoice) {
    if (this.isBusy()) return;
    this.confirmDiscard(() =>
      this.applyExercise(choice.exercise, {
        id: choice.classId,
        name: choice.className,
      }),
    );
  }

  aiMode = signal("disabled");
  aiWorkflow = signal("standard");
  analyzing = signal(false);
  externalConsent = signal(false);
  historyConsent = signal(false);
  report = signal<AnalysisReport | null>(null);
  reportMessage = signal("");
  private audioBlob: Blob | null = null;
  analyze() {
    if (
      this.saving() ||
      this.analyzing() ||
      !this.audioBlob ||
      !this.selected() ||
      !this.consent() ||
      this.aiMode() === "disabled" ||
      (this.aiMode() === "n8n" && !this.externalConsent())
    )
      return;
    this.analyzing.set(true);
    this.saving.set(true);
    this.reportMessage.set("");
    this.report.set(null);
    const session = this.savedId()
      ? of({ id: this.savedId()! })
      : this.api.post<PracticeSession>("/api/sessions", {
          exerciseId: this.selected()!.id,
          classId: this.selectedClass()?.id ?? null,
          duration: this.recordedDuration,
          consent: true,
        });
    session
      .pipe(
        tap((saved) => {
          this.savedId.set(saved.id);
          this.loadHistory();
        }),
        switchMap((saved) => from(
          this.aiWorkflow() === "oral-coach" && this.aiMode() === "n8n"
            ? toSpeechWav(this.audioBlob!) : Promise.resolve(this.audioBlob!),
        ).pipe(switchMap((audio) => {
          const form = new FormData();
          const type = audio.type.split(";")[0];
          const extension =
            type === "audio/wav" ? "wav" : type === "audio/mp4"
              ? "m4a"
              : type === "audio/ogg"
                ? "ogg"
                : "webm";
          form.append("audio", audio, "recording." + extension);
          form.append("consent", "true");
          form.append("historyConsent", String(this.historyConsent()));
          return this.api.post<AnalysisReport>(
            `/api/sessions/${saved.id}/analysis`,
            form,
          );
        }))),
      )
      .subscribe({
        next: (report) => {
          this.report.set(report);
          this.analyzing.set(false);
          this.saving.set(false);
          this.loadHistory();
          this.navigate("report");
        },
        error: (error) => {
          this.analyzing.set(false);
          this.saving.set(false);
          this.loadHistory();
          const messages: Record<number, string> = {
            401: "Votre connexion a expiré. Reconnectez-vous.",
            403: "Accès refusé. Vérifiez votre connexion.",
            409: "Analyse déjà en cours. Réessayez dans un instant.",
            413: "Audio trop volumineux (20 Mo maximum).",
            415: "Format audio non pris en charge.",
            429: "Service occupé. Réessayez dans un instant.",
            502: "Transcription ou réponse IA invalide. Votre audio reste disponible pour réessayer.",
            503: "L’analyse n’est pas disponible pour le moment. Vous pouvez sauvegarder votre session.",
            504: "Le service IA a dépassé le délai. Vous pouvez réessayer.",
          };
          this.reportMessage.set(
            messages[error.status] ||
              "Analyse impossible. Vous pouvez réessayer.",
          );
        },
      });
  }
  openReport(id: number) {
    if (this.isBusy()) return;
    const accountId = this.profile()?.id;
    this.reportMessage.set("");
    this.report.set(null);
    this.reportLoading.set(true);
    this.navigate("report");
    this.api.report(id).subscribe({
      next: (state) => {
        if (this.profile()?.id !== accountId) return;
        this.reportLoading.set(false);
        this.report.set(state.report);
        if (!state.report)
          this.reportMessage.set(
            state.status === "PROCESSING"
              ? "Analyse en cours. Réessayez dans un instant."
              : "Aucun rapport disponible pour cette session.",
          );
      },
      error: () => {
        if (this.profile()?.id === accountId) {
          this.reportLoading.set(false);
          this.reportMessage.set(
            "Impossible de charger ce rapport. Retournez dans vos sessions pour réessayer.",
          );
        }
      },
    });
  }
  loadConfig() {
    if (this.profile()?.role === "STUDENT")
      this.api.config().subscribe({
        next: (config) => { this.aiMode.set(config.mode); this.aiWorkflow.set(config.workflow ?? "standard"); },
        error: () => this.aiMode.set("disabled"),
      });
  }

  profile = signal<Profile | null>(null);
  accountLoading = signal(true);
  authBusy = signal(false);
  authRole = signal<Profile["role"] | null>(null);
  registerMode = signal(false);
  authMessage = signal("");
  history = signal<PracticeSession[]>([]);
  historyError = signal("");
  saving = signal(false);
  savedId = signal<number | null>(null);
  sessionMessage = signal("");
  name = "";
  email = "";
  password = "";
  private recordedDuration = 0;
  private startedAt = 0;
  chooseAuthRole(role: Profile["role"] | null) {
    if (this.authBusy()) return;
    this.authRole.set(role);
    this.registerMode.set(false);
    this.authMessage.set("");
    this.password = "";
    this.showPassword.set(false);
    requestAnimationFrame(() => {
      document.getElementById("auth-heading")?.focus({ preventScroll: true });
      document.getElementById("workspace")?.scrollIntoView({ block: "start" });
    });
  }
  authenticate() {
    if (this.authBusy() || !this.authRole()) return;
    const role = this.authRole();
    const register = this.registerMode();
    if (register && role !== "STUDENT") return;
    this.authBusy.set(true);
    this.authMessage.set("");
    this.api
      .post<Profile>(
        register ? "/api/auth/register" : "/api/auth/login",
        register
          ? { name: this.name, email: this.email, password: this.password }
          : { email: this.email, password: this.password, role },
      )
      .subscribe({
        next: (user) => {
          this.password = "";
          this.authBusy.set(false);
          if (register) {
            this.registerMode.set(false);
            this.authMessage.set(
              "Compte créé. Vous pouvez maintenant vous connecter.",
            );
          } else {
            this.initializeSpace(user);
          }
        },
        error: (error) => {
          this.authBusy.set(false);
          this.authMessage.set(
            error.status === 403 && !register
              ? "Connexion refusée pour cet espace. Vérifiez le profil choisi ou réessayez."
              : error.status === 409
                ? "Cette adresse est déjà utilisée."
                : error.status === 401
                  ? "Adresse ou mot de passe incorrect."
                  : error.status === 400
                    ? "Vérifiez les champs et la longueur du mot de passe."
                    : "Service indisponible. Veuillez réessayer.",
          );
        },
      });
  }
  logout() {
    if (this.isBusy()) return;
    this.mobileMenu.set(false);
    this.confirmDiscard(() => this.performLogout());
  }
  private performLogout() {
    this.authBusy.set(true);
    this.api.post<void>("/api/auth/logout", {}).subscribe({
      next: () => {
        this.profile.set(null);
        this.history.set([]);
        this.selected.set(null);
        this.selectedClass.set(null);
        this.clear();
        this.authBusy.set(false);
        this.error.set("");
        this.aiMode.set("disabled");
        this.activeView.set("practice");
        this.mobileMenu.set(false);
        this.password = "";
        this.authRole.set(null);
        this.registerMode.set(false);
        this.showPassword.set(false);
        this.authMessage.set("");
        this.email = "";
        this.name = "";
        window.history.replaceState(
          null,
          "",
          window.location.pathname + window.location.search,
        );
      },
      error: () => {
        this.authBusy.set(false);
        this.authMessage.set("Déconnexion impossible. Veuillez réessayer.");
      },
    });
  }
  loadHistory() {
    this.schoolRevision.update((value) => value + 1);
    if (this.profile()?.role !== "STUDENT") return;
    const accountId = this.profile()?.id;
    this.historyLoading.set(true);
    this.historyError.set("");
    this.api.sessions().subscribe({
      next: (data) => {
        if (this.profile()?.id === accountId) {
          this.history.set(data);
          this.historyLoading.set(false);
        }
      },
      error: () => {
        if (this.profile()?.id === accountId) {
          this.historyLoading.set(false);
          this.historyError.set(
            "Impossible de charger vos sessions. Réessayez dans un instant.",
          );
        }
      },
    });
  }
  saveSession() {
    if (
      this.saving() ||
      this.savedId() ||
      !this.audioUrl() ||
      !this.selected() ||
      !this.consent()
    )
      return;
    this.saving.set(true);
    this.sessionMessage.set("");
    this.error.set("");
    this.api
      .post<PracticeSession>("/api/sessions", {
        exerciseId: this.selected()!.id,
        classId: this.selectedClass()?.id ?? null,
        duration: this.recordedDuration,
        consent: true,
      })
      .subscribe({
        next: (session) => {
          this.savedId.set(session.id);
          this.saving.set(false);
          this.sessionMessage.set(
            "Session sauvegardée. L’audio reste uniquement sur cet appareil.",
          );
          this.loadHistory();
        },
        error: (error) => {
          this.saving.set(false);
          this.error.set(
            error.status === 401
              ? "Votre connexion a expiré. Reconnectez-vous."
              : "Sauvegarde impossible. Veuillez réessayer.",
          );
        },
      });
  }
  finalizing = signal(false);
  consent = signal(false);
  recording = signal(false);
  starting = signal(false);
  seconds = signal(0);
  audioUrl = signal("");
  private recorder: MediaRecorder | null = null;
  private stream: MediaStream | null = null;
  private timer: ReturnType<typeof setInterval> | null = null;
  select(exercise: Exercise) {
    if (this.isBusy()) return;
    this.confirmDiscard(() => this.applyExercise(exercise, null));
  }
  private applyExercise(
    exercise: Exercise,
    classroom: { id: number; name: string } | null,
  ) {
    this.clear();
    this.error.set("");
    this.selectedClass.set(classroom);
    this.selected.set(exercise);
    this.consent.set(false);
    this.navigate("practice");
  }
  async record() {
    if (
      !this.consent() ||
      this.finalizing() ||
      this.recording() ||
      this.starting() ||
      this.saving() ||
      this.profile()?.role !== "STUDENT"
    )
      return;
    this.clear();
    this.error.set("");
    this.starting.set(true);
    try {
      if (
        !navigator.mediaDevices?.getUserMedia ||
        typeof MediaRecorder === "undefined"
      )
        throw new Error("unsupported");
      this.stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      if (this.destroyed) {
        this.release();
        return;
      }
      const chunks: Blob[] = [];
      const recorder = new MediaRecorder(this.stream);
      this.recorder = recorder;
      recorder.ondataavailable = (e) => {
        if (e.data.size) chunks.push(e.data);
      };
      recorder.onstop = () => {
        this.audioBlob = new Blob(chunks, { type: recorder.mimeType });
        this.audioUrl.set(URL.createObjectURL(this.audioBlob));
        this.release();
        this.finalizing.set(false);
      };
      recorder.onerror = () => {
        this.error.set("L’enregistrement a échoué. Veuillez réessayer.");
        this.stop();
      };
      recorder.start();
      this.recording.set(true);
      const started = Date.now();
      this.startedAt = started;
      this.timer = setInterval(() => {
        this.seconds.set(
          Math.min(180, Math.floor((Date.now() - started) / 1000)),
        );
        if (this.seconds() >= 180) this.stop();
      }, 200);
    } catch {
      this.release();
      this.error.set(
        "Microphone indisponible : autorisez son accès et utilisez HTTPS ou localhost.",
      );
    } finally {
      this.starting.set(false);
    }
  }
  stop() {
    if (this.recorder?.state === "recording") {
      this.finalizing.set(true);
      this.recordedDuration = Math.min(
        180,
        (Date.now() - this.startedAt) / 1000,
      );
      this.seconds.set(Math.floor(this.recordedDuration));
      this.recorder.stop();
    }
    this.release();
  }
  private release() {
    if (this.timer) clearInterval(this.timer);
    this.timer = null;
    this.stream?.getTracks().forEach((t) => t.stop());
    this.stream = null;
    this.recording.set(false);
  }
  clear() {
    if (this.recording() || this.saving()) return;
    this.audioBlob = null;
    this.report.set(null);
    this.reportMessage.set("");
    this.externalConsent.set(false);
    this.historyConsent.set(false);
    this.recordedDuration = 0;
    this.savedId.set(null);
    this.sessionMessage.set("");
    if (this.audioUrl()) URL.revokeObjectURL(this.audioUrl());
    this.audioUrl.set("");
    this.seconds.set(0);
  }
  ngOnDestroy() {
    this.destroyed = true;
    window.removeEventListener("hashchange", this.routeListener);
    window.removeEventListener("resize", this.resizeListener);
    document.removeEventListener("keydown", this.menuKeyboard);
    if (this.recorder) this.recorder.onstop = null;
    this.stop();
    this.clear();
  }

  private http = inject(HttpClient);
  exercises = signal<Exercise[]>([]);
  language = signal("fr");
  selected = signal<Exercise | null>(null);
  error = signal("");
  labels: Record<string, string> = {
    READING: "Lecture",
    QUESTION: "Question",
    PRESENTATION: "Présentation libre",
  };
  constructor() {
    window.addEventListener("hashchange", this.routeListener);
    window.addEventListener("resize", this.resizeListener);
    document.addEventListener("keydown", this.menuKeyboard);
    this.api.me().subscribe({
      next: (user) => {
        this.accountLoading.set(false);
        this.initializeSpace(user);
      },
      error: (error) => {
        this.accountLoading.set(false);
        if (error.status !== 401)
          this.authMessage.set(
            "Le service est momentanément indisponible. Veuillez réessayer.",
          );
      },
    });
    this.retryExercises();
  }
}
bootstrapApplication(App, {
  providers: [provideHttpClient(), { provide: LOCALE_ID, useValue: "fr" }],
}).catch(console.error);
