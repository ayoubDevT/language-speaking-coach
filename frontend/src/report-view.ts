import { Component, input } from "@angular/core";
import { AnalysisReport } from "./coach-api";
import { Icon } from "./icon";
@Component({
  selector: "app-report-view",
  standalone: true,
  imports: [Icon],
  templateUrl: "./report-view.html",
})
export class ReportView {
  data = input.required<AnalysisReport>();
  phonemes(values: string[]): string[] { return values.filter(value => value.trim().length > 0); }
  errorLabel(value: string): string {
    return ({Mispronunciation: "Prononciation à retravailler", Insertion: "Ajout au texte", Omission: "Mot omis"} as Record<string, string>)[value] ?? value;
  }
}
