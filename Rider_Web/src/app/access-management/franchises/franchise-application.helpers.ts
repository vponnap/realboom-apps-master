/** The deployed application code and the legacy code used by older franchise records. */
export function isDriverApplication(code: string): boolean {
  return code === 'BESTRIDE_RIDER_APP' || code === 'RIDER';
}
