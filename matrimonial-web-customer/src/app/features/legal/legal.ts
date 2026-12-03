import { Component, inject } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';
import { BrandingService } from '../../core/services/branding.service';
import { LEGAL_DRAFT_NOTICE, LEGAL_LAST_UPDATED, LegalKind } from './legal.constants';
import { LegalDoc, buildLegalDoc } from './legal.content';

/**
 * The Terms of Use or the Privacy Policy (the route's `data.doc` says which). A public page, outside the signed-in
 * shell, so it can be read from the login page before an account exists.
 */
@Component({
  selector: 'app-legal',
  templateUrl: './legal.html',
  styleUrl: './legal.scss',
  standalone: false,
})
export class Legal {
  private readonly route = inject(ActivatedRoute);
  private readonly auth = inject(AuthService);
  readonly branding = inject(BrandingService).branding;

  readonly kind: LegalKind = this.route.snapshot.data['doc'] === 'privacy' ? 'privacy' : 'terms';
  readonly doc: LegalDoc = buildLegalDoc(this.kind, this.branding);
  readonly draftNotice = LEGAL_DRAFT_NOTICE;
  readonly lastUpdated = LEGAL_LAST_UPDATED;

  /** The other document, linked at the bottom. */
  readonly otherPath = this.kind === 'terms' ? '/legal/privacy' : '/legal/terms';
  readonly otherKey = this.kind === 'terms' ? 'customerApp.legal.otherPrivacy' : 'customerApp.legal.otherTerms';

  /** Back goes to the app when signed in, otherwise to the login page. */
  get backPath(): string {
    return this.auth.currentUser ? '/settings' : '/login';
  }

  /** Scrolls to a section without changing the URL (a plain "#section" link would fight the router's base href). */
  jump(event: Event, index: number): void {
    event.preventDefault();
    document.getElementById(`section-${index + 1}`)?.scrollIntoView({ behavior: 'smooth', block: 'start' });
  }
}
