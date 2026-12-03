import { Component, EventEmitter, HostListener, Input, Output } from '@angular/core';
import { DRAWER_DEFAULT_WIDTH } from '../ui.constants';

/**
 * Right-hand drawer for detail views and forms: `<app-side-drawer [open]="!!selected" [title]="t"
 * (closed)="selected = null">...body...<ng-container drawer-footer>...</ng-container></app-side-drawer>`.
 * Closes on Escape, backdrop click or the close button (emits `closed`; the screen owns the open state).
 * `title` must already be localised.
 */
@Component({
  selector: 'app-side-drawer',
  standalone: false,
  templateUrl: './side-drawer.html',
  styleUrl: './side-drawer.scss',
})
export class SideDrawer {
  @Input() open = false;
  @Input() title = '';
  @Input() subtitle = '';
  @Input() width = DRAWER_DEFAULT_WIDTH;
  @Output() closed = new EventEmitter<void>();

  @HostListener('document:keydown.escape')
  onEscape(): void {
    if (this.open) this.close();
  }

  close(): void {
    this.closed.emit();
  }
}
