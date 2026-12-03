import { Component, inject } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { BrandingService } from '../../core/services/branding.service';
import { ADD_PHOTO_PATH, ADD_PHOTO_QUERY, OUTCOME_PARAM, REGISTER_I18N, REGISTER_OUTCOMES, RegisterOutcome } from './register.constants';

/**
 * "Create account", the last screen: what happens next. A member who chose a password is already signed in and is pointed at their
 * profile; the others are told what to expect (a review, or to check their email / sign in). The plan comes later: staff assign
 * it after the member's payment, so nothing here sells anything.
 */
@Component({
  selector: 'app-register-done',
  templateUrl: './register-done.html',
  styleUrls: ['../login/login.scss', './register.scss'],
  standalone: false,
})
export class RegisterDone {
  private readonly route = inject(ActivatedRoute);

  readonly branding = inject(BrandingService).branding;
  readonly i18n = REGISTER_I18N;
  readonly photoPath = ADD_PHOTO_PATH;
  readonly photoQuery = ADD_PHOTO_QUERY;

  /** The outcome named in the address, or the plainest one when it is missing or unknown. */
  readonly outcome: RegisterOutcome = this.readOutcome();

  get signedIn(): boolean {
    return this.outcome === 'ready';
  }

  private readOutcome(): RegisterOutcome {
    const value = this.route.snapshot.queryParamMap.get(OUTCOME_PARAM);
    return REGISTER_OUTCOMES.find((outcome) => outcome === value) ?? 'checkEmail';
  }
}
