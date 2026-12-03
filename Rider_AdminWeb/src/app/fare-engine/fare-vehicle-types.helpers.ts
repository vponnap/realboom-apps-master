import { VehicleTypeView } from '../config-settings/vehicle-types/vehicle-types.models';

/**
 * A vehicle type offered on the fare engine (base rates, zone filter, calculator). `value` is the code sent to Pricing.
 * A built-in type carries a translation key; a type onboarded in Config settings shows the name it was given there.
 */
export interface FareVehicleOption {
  value: string;
  labelKey?: string;
  label?: string;
  /**
   * False when the type is switched off (by default, or in the rate card's city); true when it is on. Absent when it is not
   * known (the built-in types shown while the catalogue cannot be read). A type that is off still has its rates edited, so
   * they are ready when it is switched on.
   */
  offered?: boolean;
}

/**
 * The options for the vehicle types Config returned: the catalogue's own order, a built-in type keeping its translated
 * label, any other showing its configured name (API data is shown as given, not translated). Every configured type is
 * listed, switched on or not, each remembering whether it is on.
 */
export function toFareVehicleOptions(types: readonly VehicleTypeView[], knownLabelKeys: Readonly<Record<string, string>>): FareVehicleOption[] {
  return [...types]
    .sort((a, b) => a.sortOrder - b.sortOrder || a.code.localeCompare(b.code))
    .map((type) => {
      const offered = type.availableInCity ?? type.active;
      const label = knownLabelKeys[type.code] ? { labelKey: knownLabelKeys[type.code] } : { label: type.name || type.code };
      return { value: type.code, ...label, ...(offered === undefined || offered === null ? {} : { offered }) };
    });
}

/** The rates map with a row for every offered type (untouched ones empty); rates of codes not on offer are kept, never dropped. */
export function withOfferedTypeRows<T>(rates: Readonly<Record<string, T>>, offered: readonly FareVehicleOption[], empty: T): Record<string, T> {
  const rows = offered.reduce((acc, option) => {
    acc[option.value] = { ...empty, ...(rates[option.value] ?? {}) };
    return acc;
  }, {} as Record<string, T>);
  const kept = Object.fromEntries(Object.entries(rates).filter(([code]) => !(code in rows)));
  return { ...rows, ...kept };
}
