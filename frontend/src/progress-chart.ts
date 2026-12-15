import { Component, input, signal, computed } from "@angular/core";
import { DatePipe } from "@angular/common";
import { Progress, ProgressPoint } from "./coach-api";
@Component({
  selector: "app-progress-chart",
  standalone: true,
  imports: [DatePipe],
  template: `
    @if (data(); as progress) {
      @if (progress.source === "DEMO") {
        <p class="demo-notice">
          <strong>Progression de démonstration</strong> — ces données ne
          mesurent pas votre voix.
        </p>
      }
      <div class="scores">
        <p>
          <strong>{{ progress.points.length }}</strong
          ><br />Rapports analysés
        </p>
        <p>
          <strong>{{ format(progress.averageFluency) }}</strong
          ><br />Fluidité moyenne / 100
        </p>
        <p>
          <strong>{{ format(progress.averagePronunciation) }}</strong
          ><br />Prononciation estimée / 100
        </p>
        <p>
          <strong>{{
            progress.fluencyChange === null
              ? "—"
              : (progress.fluencyChange > 0 ? "+" : "") + progress.fluencyChange
          }}</strong
          ><br />Écart première / dernière session
        </p>
      </div>
      @if (progress.points.length) {
        <p class="chart-legend">
          <span>● Fluidité</span> · <span>┄ Prononciation estimée</span>
        </p>
        <svg
          class="progress-chart"
          viewBox="0 0 640 235"
          role="group"
          aria-label="Courbe des scores par date, de zéro à cent"
        >
          <title>
            Fluidité et prononciation estimée selon la date de la session
          </title>
          @for (value of [0, 50, 100]; track value) {
            <line
              x1="40"
              x2="615"
              [attr.y1]="y(value)"
              [attr.y2]="y(value)"
              stroke="#e9eaf1"
            />
            <text x="4" [attr.y]="y(value) + 4" font-size="12">
              {{ value }}
            </text>
          }
          <path
            [attr.d]="path('fluencyScore')"
            fill="none"
            stroke="#5b5de5"
            stroke-width="3"
          />
          <path
            [attr.d]="path('pronunciationScore')"
            fill="none"
            stroke="#be7e32"
            stroke-width="2"
            stroke-dasharray="6 5"
          />
          @for (
            point of progress.points;
            track point.sessionId;
            let i = $index
          ) {
            <circle
              [attr.cx]="x(i)"
              [attr.cy]="y(point.fluencyScore)"
              r="5"
              fill="#5b5de5"
              tabindex="0"
              role="button"
              [attr.aria-label]="
                point.title + ', fluidité ' + point.fluencyScore
              "
              (focus)="active.set(point.sessionId)"
              (mouseenter)="active.set(point.sessionId)"
              (click)="active.set(point.sessionId)"
              (keydown.enter)="active.set(point.sessionId)"
              (keydown.space)="
                $event.preventDefault(); active.set(point.sessionId)
              "
            >
              <title>
                {{ point.date | date: "dd/MM/yyyy HH:mm" }} ·
                {{ point.title }} : {{ point.fluencyScore }} / 100
              </title>
            </circle>
          }
          <text x="40" y="227" font-size="12">
            {{ progress.points[0].date | date: "dd/MM/yyyy" }}
          </text>
          <text x="615" y="227" text-anchor="end" font-size="12">
            {{
              progress.points[progress.points.length - 1].date
                | date: "dd/MM/yyyy"
            }}
          </text>
        </svg>
        @if (selected(); as point) {
          <p aria-live="polite">
            {{ point.date | date: "dd/MM/yyyy HH:mm" }} · {{ point.title }} ·
            {{ point.wordsPerMinute.toFixed(1) }} mots/min · Fluidité
            {{ point.fluencyScore }} / 100
          </p>
        }
        @if (progress.points.length === 1) {
          <p>
            Un premier résultat est disponible. Une deuxième session permettra
            de suivre son évolution.
          </p>
        }
        <details>
          <summary>Afficher les résultats sous forme de tableau</summary>
          <div class="table-scroll">
            <table>
              <caption>
                Scores des sessions analysées
              </caption>
              <thead>
                <tr>
                  <th>Date</th>
                  <th>Exercice</th>
                  <th>Fluidité</th>
                  <th>Prononciation estimée</th>
                </tr>
              </thead>
              <tbody>
                @for (point of progress.points; track point.sessionId) {
                  <tr>
                    <td>{{ point.date | date: "dd/MM/yyyy HH:mm" }}</td>
                    <td>{{ point.title }}</td>
                    <td>{{ point.fluencyScore }}</td>
                    <td>{{ point.pronunciationScore ?? "—" }}</td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        </details>
      } @else {
        <p>
          Aucun rapport pour ces filtres. Réalisez puis analysez un exercice
          pour alimenter la courbe.
        </p>
      }
      <p class="muted">
        Estimation pédagogique, sans valeur d’évaluation officielle. Les scores
        peuvent varier selon la difficulté des exercices.
      </p>
    }
  `,
})
export class ProgressChart {
  data = input<Progress | null>(null);
  active = signal<number | null>(null);
  selected = computed(
    () =>
      this.data()?.points.find((p) => p.sessionId === this.active()) ??
      this.data()?.points.at(-1),
  );
  format(value: number | null) {
    return value === null ? "—" : value.toFixed(1);
  }
  y(score: number) {
    return 200 - score * 1.8;
  }
  x(index: number) {
    const points = this.data()!.points;
    if (points.length === 1) return 327;
    const first = Date.parse(points[0].date),
      last = Date.parse(points.at(-1)!.date);
    return (
      40 +
      575 *
        (last === first
          ? index / (points.length - 1)
          : (Date.parse(points[index].date) - first) / (last - first))
    );
  }
  path(key: "fluencyScore" | "pronunciationScore") {
    let start = true;
    return this.data()!
      .points.map((point, i) => {
        const value = point[key];
        if (value === null) {
          start = true;
          return "";
        }
        const command = start ? "M" : "L";
        start = false;
        return `${command}${this.x(i)},${this.y(value)}`;
      })
      .join(" ");
  }
}
