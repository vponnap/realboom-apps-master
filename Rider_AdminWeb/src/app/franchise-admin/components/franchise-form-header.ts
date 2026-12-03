import { Component, EventEmitter, Input, Output } from '@angular/core';

/**
 * The top of a rule screen's add / change / new-version page, laid out like the UAM form pages: a back button, the page title
 * and a breadcrumb back to the list. The texts come in already translated.
 */
@Component({
  selector: 'app-franchise-form-header',
  standalone: false,
  templateUrl: './franchise-form-header.html',
  styleUrl: './franchise-component.scss',
})
export class FranchiseFormHeader {
  /** The area the screen belongs to (the first breadcrumb). */
  @Input() kicker = '';
  /** The list's title (the breadcrumb that goes back). */
  @Input({ required: true }) listTitle = '';
  @Input({ required: true }) title = '';
  @Input() backLabel = '';
  @Output() back = new EventEmitter<void>();
}
