/** An action waiting for the user's inline (non-modal) confirmation in a config list. */
export interface PendingConfirm {
  /** Translation key of the short heading. */
  titleKey: string;
  /** Translation key of the question. */
  messageKey: string;
  /** Interpolation params for the heading and question. */
  params?: Record<string, unknown>;
  /** Visual tone of the confirmation bar. */
  variant: 'primary' | 'warning' | 'danger';
  /** Translation key of the confirm button; defaults to the generic Confirm label. */
  confirmKey?: string;
  /** Executes the confirmed action. */
  run: () => void;
}

/** Id of the confirmation bar element, used to scroll it into view and focus it. */
export const INLINE_CONFIRM_BAR_ID = 'cfgConfirmBar';

/** Scrolls the inline confirmation bar into view and moves focus to it (it announces itself via role="alert"). */
export function revealConfirmBar(): void {
  setTimeout(() => {
    const el = document.getElementById(INLINE_CONFIRM_BAR_ID);
    el?.scrollIntoView({ block: 'nearest' });
    el?.focus();
  });
}

/** Moves focus to a form section heading (or any element) after it renders. */
export function focusLater(el: () => HTMLElement | undefined | null): void {
  setTimeout(() => el()?.focus());
}
