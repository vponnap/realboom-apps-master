import { Component, EventEmitter, Input, Output } from '@angular/core';
import { FormControl } from '@angular/forms';

/** Asks for the last day of a rule in force (the only thing that may change on it) and confirms. */
@Component({
  selector: 'app-franchise-close-panel',
  standalone: false,
  templateUrl: './franchise-close-panel.html',
  styleUrl: './franchise-component.scss',
})
export class FranchiseClosePanel {
  @Input({ required: true }) day!: FormControl<string>;
  /** The earliest day that may be chosen (today); an end date in the past is refused by the server. */
  @Input() minDay = '';
  @Input() busy = false;
  @Output() confirmed = new EventEmitter<void>();
  @Output() cancelled = new EventEmitter<void>();
}
