import { Component } from '@angular/core';
import { Observable } from 'rxjs';
import { Toast, ToastService, ToastType } from '../../services/toast-service';

@Component({
  selector: 'app-toast-host',
  templateUrl: './toast-host.html',
  styleUrl: './toast-host.scss',
  standalone: false,
})
export class ToastHost {
  toasts$: Observable<Toast[]>;

  constructor(private service: ToastService) {
    this.toasts$ = this.service.toasts$;
  }

  dismiss(id: number): void {
    this.service.remove(id);
  }

  trackById(_: number, t: Toast): number {
    return t.id;
  }

  icon(type: ToastType): string {
    const map: Record<ToastType, string> = {
      success: 'bi-check-circle-fill',
      error:   'bi-x-circle-fill',
      warning: 'bi-exclamation-triangle-fill',
      info:    'bi-info-circle-fill',
    };
    return map[type];
  }
}
