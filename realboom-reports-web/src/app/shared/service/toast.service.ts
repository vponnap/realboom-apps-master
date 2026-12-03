import { Injectable, inject } from '@angular/core';
import { RouNotificationService } from 'rou-shared-lib';

/**
 * Adapter for the original app's toast service. Same public methods (`success(title, message)`,
 * `error(title, message)`); the toast itself is raised through rou-shared-lib's RouNotificationService, which
 * Rider_Web renders in its `<rou-toast-host>`. The original toast container component is therefore not copied.
 */
@Injectable({
  providedIn: 'root'
})
export class ToastService {
  private readonly notifier = inject(RouNotificationService);

  success(title: string, message: string): void {
    this.notifier.success(this.text(title, message));
  }

  error(title: string, message: string): void {
    this.notifier.error(this.text(title, message));
  }

  /** The original showed a title line and a message line; the host's toast has one line: "title: message". */
  private text(title: string, message: string): string {
    return [title, message].filter((part) => !!part && part !== 'undefined').join(': ');
  }
}
