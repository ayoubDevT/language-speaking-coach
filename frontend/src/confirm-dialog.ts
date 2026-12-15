import {
  Component,
  ElementRef,
  afterNextRender,
  input,
  output,
  viewChild,
} from "@angular/core";
import { Icon } from "./icon";
export interface Confirmation {
  title: string;
  message: string;
  label: string;
  action: () => void;
}
@Component({
  selector: "app-confirm-dialog",
  standalone: true,
  imports: [Icon],
  template: `<dialog
    #dialog
    aria-labelledby="confirmation-title"
    (cancel)="$event.preventDefault(); dismiss()"
    (click)="backdrop($event)"
  >
    <div class="dialog-content">
      <span class="dialog-symbol"><app-icon name="info" /></span>
      <h2 id="confirmation-title">{{ title() }}</h2>
      <p>{{ message() }}</p>
      <div class="dialog-actions">
        <button
          type="button"
          class="btn btn-secondary"
          autofocus
          (click)="dismiss()"
        >
          Annuler</button
        ><button type="button" class="btn btn-danger" (click)="accept()">
          {{ label() }}
        </button>
      </div>
    </div>
  </dialog>`,
})
export class ConfirmDialog {
  title = input.required<string>();
  message = input.required<string>();
  label = input("Confirmer");
  accepted = output<void>();
  dismissed = output<void>();
  dialog = viewChild.required<ElementRef<HTMLDialogElement>>("dialog");
  constructor() {
    afterNextRender(() => this.dialog().nativeElement.showModal());
  }
  accept() {
    this.dialog().nativeElement.close();
    this.accepted.emit();
  }
  dismiss() {
    this.dialog().nativeElement.close();
    this.dismissed.emit();
  }
  backdrop(event: MouseEvent) {
    if (event.target === this.dialog().nativeElement) {
      const r = this.dialog().nativeElement.getBoundingClientRect();
      if (
        event.clientX < r.left ||
        event.clientX > r.right ||
        event.clientY < r.top ||
        event.clientY > r.bottom
      )
        this.dismiss();
    }
  }
}
