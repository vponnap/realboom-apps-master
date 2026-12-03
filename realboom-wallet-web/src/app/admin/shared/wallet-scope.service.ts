import { Injectable } from '@angular/core';
import { BehaviorSubject } from 'rxjs';

/** What the admin reads currently show, as the scope banner draws it. */
export interface WalletScopeState {
  /** True while the admin reads ask for every organization together. */
  allOrganizations: boolean;
  /** True once a combined read has worked, so the person may switch between the two views. */
  canSwitch: boolean;
}

/**
 * Whether the admin reads show every organization together instead of the session's own. Only the platform organization is let
 * into the combined view (the server answers FORBIDDEN to anyone else), so the first supported read asks for it and falls back to
 * the own organization when refused (see WalletHttpService). Home, Overview and the scope banner switch it from there.
 */
@Injectable({ providedIn: 'root' })
export class WalletScopeService {
  private readonly stateSubject = new BehaviorSubject<WalletScopeState>({ allOrganizations: false, canSwitch: false });
  private known = false;

  /** The current view, for the banner (`async` pipe). */
  readonly state$ = this.stateSubject.asObservable();

  /** True once the server has said whether the combined view is available to this person. */
  get resolved(): boolean {
    return this.known;
  }

  get allOrganizations(): boolean {
    return this.stateSubject.value.allOrganizations;
  }

  get canSwitch(): boolean {
    return this.stateSubject.value.canSwitch;
  }

  /** Records the view the person is now looking at; `allOrganizations` is only ever set after the server allowed it. */
  set(allOrganizations: boolean): void {
    this.known = true;
    this.stateSubject.next({ allOrganizations, canSwitch: this.canSwitch || allOrganizations });
  }

  /** The server refused the combined view: this person sees their own organization only, and no switch is offered. */
  markOwnOnly(): void {
    this.known = true;
    this.stateSubject.next({ allOrganizations: false, canSwitch: false });
  }

  /** Switches between the two views (only meaningful when {@link canSwitch}). */
  toggle(): void {
    if (this.canSwitch) {
      this.set(!this.allOrganizations);
    }
  }
}
