import { FRANCHISE_OWNER_DRIVERS_URL_PREFIX, FRANCHISE_OWNER_DRIVERS_URL_SUFFIX } from './driver-onboarding.constants';
import { DriverFranchiseCity, DriverFranchiseOption, OnboardingSchemaField } from './onboarding-schema.models';

/** Rider_Web's drivers list of one franchise, where a franchise owner returns after onboarding. */
export function franchiseOwnerDriversUrl(franchiseId: string): string {
  return `${FRANCHISE_OWNER_DRIVERS_URL_PREFIX}/${encodeURIComponent(franchiseId)}/${FRANCHISE_OWNER_DRIVERS_URL_SUFFIX}`;
}

/** The cities of the franchise options, once each, sorted by name (options with no city are left out). */
export function franchiseCities(options: readonly DriverFranchiseOption[]): DriverFranchiseCity[] {
  const byId = new Map<string, DriverFranchiseCity>();
  for (const option of options) {
    if (option.cityId && !byId.has(option.cityId)) {
      byId.set(option.cityId, { cityId: option.cityId, cityName: option.cityName || option.cityId });
    }
  }
  return [...byId.values()].sort((a, b) => a.cityName.localeCompare(b.cityName));
}

/** The text shown for a SELECT option: its label from the form, else the code itself. */
export function optionLabel(field: Pick<OnboardingSchemaField, 'optionLabels'>, code: string): string {
  return field.optionLabels?.[code] ?? code;
}

/** The franchises of one city, sorted by name; none when no city is chosen. */
export function franchisesInCity(options: readonly DriverFranchiseOption[], cityId: string | null): DriverFranchiseOption[] {
  if (!cityId) return [];
  return options.filter((option) => option.cityId === cityId).sort((a, b) => a.name.localeCompare(b.name));
}
