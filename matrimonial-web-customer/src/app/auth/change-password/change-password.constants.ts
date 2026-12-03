/** Which password boxes currently show their text. */
export interface PasswordVisibility {
  current: boolean;
  newPassword: boolean;
  confirm: boolean;
}

/** Translation keys used by the change-password screen (the new/confirm wording is shared with the forgot-password step of the login screen). */
export const CHANGE_PASSWORD_I18N = {
  ariaLabel: 'customerApp.changePassword.ariaLabel',
  title: 'customerApp.changePassword.title',
  description: 'customerApp.changePassword.description',
  descriptionVoluntary: 'customerApp.changePassword.descriptionVoluntary',
  currentLabel: 'customerApp.changePassword.currentLabel',
  currentLabelVoluntary: 'customerApp.changePassword.currentLabelVoluntary',
  cancel: 'customerApp.changePassword.cancel',
  currentPlaceholder: 'customerApp.changePassword.currentPlaceholder',
  currentInvalid: 'customerApp.changePassword.currentInvalid',
  newLabel: 'customerApp.login.forgot.newPassword.label',
  newPlaceholder: 'customerApp.login.forgot.newPassword.placeholder',
  newInvalid: 'customerApp.login.forgot.newPassword.invalid',
  confirmLabel: 'customerApp.login.forgot.confirmPassword.label',
  confirmInvalid: 'customerApp.login.forgot.confirmPassword.invalid',
  submit: 'customerApp.changePassword.submit',
  submitting: 'customerApp.changePassword.submitting',
  signOut: 'customerApp.changePassword.signOut',
  successTitle: 'customerApp.changePassword.successTitle',
  successMessage: 'customerApp.changePassword.successMessage',
  successMessageForced: 'customerApp.changePassword.successMessageForced',
  successContinue: 'customerApp.changePassword.successContinue',
  successGreeting: 'customerApp.changePassword.successGreeting',
  successProfile: 'customerApp.changePassword.successProfile',
  successRedirect: 'customerApp.changePassword.successRedirect',
  show: 'customerApp.password.show',
  hide: 'customerApp.password.hide',
  logoAlt: 'customerApp.login.logoAlt',
} as const;

/** Seconds the confirmation stays before the member is taken to the home page on their own. */
export const REDIRECT_SECONDS = 10;
