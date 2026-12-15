import {
  Component,
  input,
  output,
  signal,
  inject,
  OnChanges,
  OnDestroy,
  SimpleChanges,
} from "@angular/core";
import { DatePipe } from "@angular/common";
import { Icon } from "./icon";
import { ReportView } from "./report-view";
import { ConfirmDialog, Confirmation } from "./confirm-dialog";
import { FormsModule } from "@angular/forms";
import {
  CoachApi,
  Profile,
  Exercise,
  Classroom,
  StudentClass,
  Dashboard,
  Progress,
  AnalysisReport,
  StudentResult,
} from "./coach-api";
import { ProgressChart } from "./progress-chart";
import { Subscription } from "rxjs";
export interface ClassChoice {
  exercise: Exercise;
  classId: number;
  className: string;
}
@Component({
  selector: "app-school-panel",
  standalone: true,
  imports: [
    FormsModule,
    ProgressChart,
    DatePipe,
    Icon,
    ReportView,
    ConfirmDialog,
  ],
  templateUrl: "./school-panel.html",
})
export class SchoolPanel implements OnChanges, OnDestroy {
  user = input.required<Profile>();
  catalog = input<Exercise[]>([]);
  revision = input(0);
  view = input<"classes" | "progress">("classes");
  creatingClass = signal(false);
  copied = signal(false);
  confirmation = signal<Confirmation | null>(null);
  dashboardLoading = signal(false);
  async copyCode() {
    const code = this.dashboard()?.classroom.inviteCode;
    if (!code) return;
    try {
      await navigator.clipboard.writeText(code);
      this.copied.set(true);
    } catch {
      this.error.set(
        "Copie indisponible. Sélectionnez le code affiché pour le copier.",
      );
    }
  }
  acceptConfirmation() {
    const request = this.confirmation();
    this.confirmation.set(null);
    request?.action();
  }

  locked = input(false);
  choose = output<ClassChoice>();
  private api = inject(CoachApi);
  private reads = new Subscription();
  private writes = new Subscription();
  classes = signal<Classroom[]>([]);
  studentClasses = signal<StudentClass[]>([]);
  dashboard = signal<Dashboard | null>(null);
  progress = signal<Progress | null>(null);
  studentDetail = signal<StudentResult | null>(null);
  teacherReport = signal<AnalysisReport | null>(null);
  selectedClass = signal<number | null>(null);
  busy = signal(false);
  loading = signal(false);
  message = signal("");
  error = signal("");
  source = "N8N";
  language = "all";
  className = "";
  code = "";
  assignmentId = 0;
  newExercise = {
    language: "fr",
    type: "READING",
    level: "A2",
    title: "",
    instruction: "",
    referenceText: "",
  };
  ngOnChanges(changes: SimpleChanges) {
    if (changes["user"] || changes["view"] || changes["revision"])
      this.refresh();
  }
  ngOnDestroy() {
    this.reads.unsubscribe();
    this.writes.unsubscribe();
  }
  refresh() {
    this.reads.unsubscribe();
    this.reads = new Subscription();
    this.error.set("");
    this.loading.set(true);
    this.dashboardLoading.set(false);
    this.teacherReport.set(null);
    this.studentDetail.set(null);
    if (this.user().role === "TEACHER") {
      this.dashboard.set(null);
      this.reads.add(
        this.api.get<Classroom[]>("/api/teacher/classes").subscribe({
          next: (classes) => {
            this.classes.set(classes);
            this.loading.set(false);
            let id = this.selectedClass();
            if (!id || !classes.some((c) => c.id === id))
              id = classes[0]?.id ?? null;
            this.selectedClass.set(id);
            if (id) this.loadDashboard(id);
            else this.dashboard.set(null);
          },
          error: () => this.failRead(),
        }),
      );
    } else if (this.view() === "classes") {
      this.reads.add(
        this.api.get<StudentClass[]>("/api/classes").subscribe({
          next: (classes) => {
            this.studentClasses.set(classes);
            this.loading.set(false);
          },
          error: () => this.failRead(),
        }),
      );
    } else {
      this.progress.set(null);
      this.reads.add(
        this.api.get<Progress>("/api/progress" + this.filters()).subscribe({
          next: (data) => {
            this.progress.set(data);
            this.loading.set(false);
          },
          error: () => this.failRead(),
        }),
      );
    }
  }

  filters() {
    return `?source=${this.source}&language=${this.language}`;
  }
  failRead() {
    this.loading.set(false);
    this.dashboardLoading.set(false);
    this.error.set("Chargement impossible. Veuillez réessayer.");
  }
  selectClass(id: number) {
    if (this.busy()) return;
    this.selectedClass.set(id);
    this.dashboard.set(null);
    this.refresh();
  }
  loadDashboard(id: number) {
    this.dashboardLoading.set(true);
    this.copied.set(false);
    this.reads.add(
      this.api
        .get<Dashboard>(`/api/teacher/classes/${id}` + this.filters())
        .subscribe({
          next: (data) => {
            this.dashboard.set(data);
            this.dashboardLoading.set(false);
            requestAnimationFrame(() => {
              const list = document.querySelector<HTMLElement>(".class-list");
              const active = list?.querySelector<HTMLElement>("button.active");
              if (list && active)
                list.scrollLeft +=
                  active.getBoundingClientRect().left -
                  list.getBoundingClientRect().left;
            });
          },
          error: () => this.failRead(),
        }),
    );
  }
  private write<T>(
    request: import("rxjs").Observable<T>,
    done?: (data: T) => void,
  ) {
    if (this.busy()) return;
    this.busy.set(true);
    this.error.set("");
    this.message.set("");
    this.writes.add(
      request.subscribe({
        next: (data) => {
          this.busy.set(false);
          done?.(data);
          this.message.set("Modification enregistrée.");
          this.refresh();
        },
        error: (error) => {
          this.busy.set(false);
          this.error.set(
            error.status === 404
              ? "Classe, code ou exercice introuvable."
              : error.status === 400
                ? "Vérifiez les champs saisis."
                : error.status === 401
                  ? "Votre connexion a expiré. Reconnectez-vous."
                  : "Modification impossible. Réessayez.",
          );
        },
      }),
    );
  }
  createClass() {
    if (!this.className.trim()) return;
    this.write(
      this.api.post<Classroom>("/api/teacher/classes", {
        name: this.className,
      }),
      (data) => {
        this.className = "";
        this.creatingClass.set(false);
        this.selectedClass.set(data.id);
      },
    );
  }
  join() {
    if (!this.code.trim()) return;
    this.write(
      this.api.post<void>("/api/classes/join", { code: this.code }),
      () => (this.code = ""),
    );
  }
  leave(id: number) {
    this.confirmation.set({
      title: "Quitter cette classe ?",
      message:
        "Votre enseignant ne pourra plus consulter vos résultats de cette classe. Votre historique personnel sera conservé.",
      label: "Quitter la classe",
      action: () =>
        this.write(this.api.remove(`/api/classes/${id}/membership`)),
    });
  }
  assign() {
    if (!this.selectedClass() || !this.assignmentId) return;
    this.write(
      this.api.post<void>(
        `/api/teacher/classes/${this.selectedClass()}/assignments`,
        { exerciseId: Number(this.assignmentId) },
      ),
    );
  }
  unassign(id: number) {
    this.confirmation.set({
      title: "Retirer cet exercice ?",
      message:
        "Il ne sera plus proposé dans cette classe. Les sessions déjà réalisées seront conservées.",
      label: "Retirer l’exercice",
      action: () =>
        this.write(
          this.api.remove(
            `/api/teacher/classes/${this.selectedClass()}/assignments/${id}`,
          ),
        ),
    });
  }
  remove(id: number) {
    this.confirmation.set({
      title: "Retirer cet étudiant ?",
      message:
        "Vous ne pourrez plus consulter ses rapports de classe. Son compte et son historique personnel seront conservés.",
      label: "Retirer de la classe",
      action: () =>
        this.write(
          this.api.remove(
            `/api/teacher/classes/${this.selectedClass()}/students/${id}`,
          ),
        ),
    });
  }
  createExercise() {
    if (!this.selectedClass()) return;
    this.write(
      this.api.post<Exercise>(
        `/api/teacher/classes/${this.selectedClass()}/exercises`,
        this.newExercise,
      ),
      () => {
        this.newExercise = {
          ...this.newExercise,
          title: "",
          instruction: "",
          referenceText: "",
        };
      },
    );
  }
  detail(student: StudentResult) {
    this.teacherReport.set(null);
    this.studentDetail.set(null);
    this.reads.add(
      this.api
        .get<Progress>(
          `/api/teacher/classes/${this.selectedClass()}/students/${student.id}` +
            this.filters(),
        )
        .subscribe({
          next: (progress) => this.studentDetail.set({ ...student, progress }),
          error: () => this.failRead(),
        }),
    );
  }
  report(student: number, session: number) {
    this.teacherReport.set(null);
    this.reads.add(
      this.api
        .get<AnalysisReport>(
          `/api/teacher/classes/${this.selectedClass()}/students/${student}/reports/${session}`,
        )
        .subscribe({
          next: (report) => this.teacherReport.set(report),
          error: () => this.failRead(),
        }),
    );
  }
  pick(exercise: Exercise, classroom: Classroom) {
    if (!this.locked() && !this.busy())
      this.choose.emit({
        exercise,
        classId: classroom.id,
        className: classroom.name,
      });
  }
}
