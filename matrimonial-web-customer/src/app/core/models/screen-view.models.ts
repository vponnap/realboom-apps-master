/** One opened screen, as accepted by the audit service (Rider_AuditService ScreenViewInput). */
export interface ScreenViewEvent {
  eventId: string;
  screenKey: string;
  occurredAt: string;
  appChannel: string;
  feature: string;
  details: { platform: string; previousScreenKey?: string };
}
