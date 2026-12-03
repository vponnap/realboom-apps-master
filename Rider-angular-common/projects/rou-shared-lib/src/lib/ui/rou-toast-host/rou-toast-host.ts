import { Component, Input } from '@angular/core';
import { Observable } from 'rxjs';
import { RouToast, RouToastService, RouToastType } from '../rou-toast.service';

/** Renders the toasts raised through RouNotificationService. Place one in the app shell. */
@Component({
  selector: 'rou-toast-host',
  templateUrl: './rou-toast-host.html',
  styleUrl: './rou-toast-host.scss',
  standalone: false,
})
export class RouToastHost {
  /** Accessible label of each toast's close button; pass the app's translated text. */
  @Input() dismissLabel = 'Dismiss';

  toasts$: Observable<RouToast[]>;

  constructor(private service: RouToastService) {
    this.toasts$ = this.service.toasts$;
  }

  dismiss(id: number): void {
    this.service.remove(id);
  }

  trackById(_: number, t: RouToast): number {
    return t.id;
  }

  icon(type: RouToastType): string {
    const map: Record<RouToastType, string> = {
      success: 'bi-check-circle-fill',
      error:   'bi-x-circle-fill',
      warning: 'bi-exclamation-triangle-fill',
      info:    'bi-info-circle-fill',
    };
    return map[type];
  }
}
