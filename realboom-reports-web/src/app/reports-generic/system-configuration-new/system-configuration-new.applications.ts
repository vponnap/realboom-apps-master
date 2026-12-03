import { RouApplication } from 'rou-shared-lib';

/** What the picker on step 1 needs: the organization's applications and the codes that already have a configuration. */
export interface ApplicationPickerData {
  applications: RouApplication[];
  /** Product names of the existing system configurations (empty when they could not be read). */
  usedCodes: string[];
}

/** Where the picker is: waiting for the lookup, failed, or ready to show its choices. */
export type ApplicationPickerStatus = 'loading' | 'error' | 'ready';

/** The part of the system configuration list response the picker reads. */
export interface SystemConfigListResponse {
  success?: boolean;
  responseObject?: { records?: ReadonlyArray<{ productName?: string | null }> | null } | null;
}

/** Product names (application codes) of the configurations in a list response; blanks are dropped. */
export function usedProductNamesOf(response: SystemConfigListResponse | null | undefined): string[] {
  if (!response?.success) {
    return [];
  }
  const names = (response.responseObject?.records ?? []).map((r) => r.productName ?? '').filter((n) => n !== '');
  return Array.from(new Set(names));
}

/** The application of a code, if the lookup has it. */
export function findApplication(applications: readonly RouApplication[], code: string | null | undefined): RouApplication | undefined {
  return code ? applications.find((a) => a.code === code) : undefined;
}

/** The applications still without a configuration. */
export function availableApplications(applications: readonly RouApplication[], usedCodes: readonly string[]): RouApplication[] {
  return applications.filter((a) => !usedCodes.includes(a.code));
}

/** True for a stored product name that is not a UAM application code (a free-text name from before the picker). */
export function isLegacyProductName(productName: string | null | undefined, applications: readonly RouApplication[]): boolean {
  return !!productName && !findApplication(applications, productName);
}

/** "Name (CODE)" for a known application, the stored text itself otherwise. */
export function applicationDisplayName(productName: string | null | undefined, applications: readonly RouApplication[]): string {
  const app = findApplication(applications, productName);
  return app ? `${app.name} (${app.code})` : (productName ?? '');
}
