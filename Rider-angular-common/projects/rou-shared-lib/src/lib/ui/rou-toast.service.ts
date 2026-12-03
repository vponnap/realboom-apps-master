import { Injectable } from '@angular/core';
import { BehaviorSubject } from 'rxjs';

export type RouToastType = 'success' | 'error' | 'warning' | 'info';

export interface RouToast {
  id: number;
  type: RouToastType;
  message: string;
  duration: number;
}

/** The stack of toast messages shown by `<rou-toast-host>`. Use RouNotificationService to raise them. */
@Injectable({ providedIn: 'root' })
export class RouToastService {
  private _id = 0;
  private _toasts$ = new BehaviorSubject<RouToast[]>([]);
  readonly toasts$ = this._toasts$.asObservable();

  add(type: RouToastType, message: string, duration: number): void {
    const id = ++this._id;
    this._toasts$.next([...this._toasts$.value, { id, type, message, duration }]);
    setTimeout(() => this.remove(id), duration);
  }

  remove(id: number): void {
    this._toasts$.next(this._toasts$.value.filter(t => t.id !== id));
  }
}
