import {
  CITY_SETTING_LABEL_KEYS,
  RADIUS_STEPS_MAX_COUNT,
  RADIUS_STEPS_MIN_COUNT,
  RADIUS_STEPS_SEPARATOR,
  RADIUS_STEP_MAX_KM,
  RADIUS_STEP_MIN_KM,
} from './city-settings.constants';
import { CitySettingDef, CitySettingRow, MessageRef, VehicleStepsRow } from './city-settings.models';
import { SettingDetailView } from './settings/config-settings.models';

/**
 * The value that applies in `cityCode` and where it comes from, from a setting's detail: the city's own override,
 * else the global value, else the catalogue default (the same order as Rider_ConfigService's SettingResolver).
 */
export function resolveCitySetting(def: CitySettingDef, detail: SettingDetailView | null, cityCode: string): CitySettingRow {
  if (!detail) return { def, definition: null, cityValue: null, effective: null, source: 'DEFAULT', pending: null };
  const cityValue = detail.cityOverrides?.find((o) => o.cityCode === cityCode) ?? null;
  const pending = cityValue?.pending ?? null;
  if (cityValue && cityValue.value !== null && cityValue.value !== undefined) {
    return { def, definition: detail.definition, cityValue, effective: cityValue.value, source: 'CITY', pending };
  }
  const global = detail.globalValue?.value;
  if (global !== null && global !== undefined) {
    return { def, definition: detail.definition, cityValue, effective: detail.effectiveGlobal ?? global, source: 'GLOBAL', pending };
  }
  return {
    def,
    definition: detail.definition,
    cityValue,
    effective: detail.effectiveGlobal ?? detail.definition.defaultValue,
    source: 'DEFAULT',
    pending,
  };
}

/** Translation key of a setting's readable name, or null when the screens do not name it. */
export function settingLabelKey(key: string): string | null {
  return CITY_SETTING_LABEL_KEYS[key] ?? null;
}

/** "2, 4, 6" (commas, spaces or semicolons) to numbers; null when a part is not a number. Empty text gives []. */
export function parseStepsText(text: string): number[] | null {
  const parts = (text ?? '')
    .split(/[\s,;]+/)
    .map((p) => p.trim())
    .filter(Boolean);
  const numbers = parts.map((p) => Number(p));
  return numbers.every((n) => Number.isFinite(n)) ? numbers : null;
}

/**
 * The first rule the steps break, or null: 1 to 6 steps, each 0.5 to 50 km, strictly ascending, and the last one not
 * beyond the maximum pickup distance when that is known.
 */
export function stepsError(steps: readonly number[], maxPickupKm: number | null = null): MessageRef | null {
  if (steps.length < RADIUS_STEPS_MIN_COUNT || steps.length > RADIUS_STEPS_MAX_COUNT) {
    return { key: 'adminConfigCities.dispatch.errors.stepsCount', params: { min: RADIUS_STEPS_MIN_COUNT, max: RADIUS_STEPS_MAX_COUNT } };
  }
  if (steps.some((s) => !Number.isFinite(s) || s < RADIUS_STEP_MIN_KM || s > RADIUS_STEP_MAX_KM)) {
    return { key: 'adminConfigCities.dispatch.errors.stepsRange', params: { min: RADIUS_STEP_MIN_KM, max: RADIUS_STEP_MAX_KM } };
  }
  if (steps.some((s, i) => i > 0 && s <= steps[i - 1])) {
    return { key: 'adminConfigCities.dispatch.errors.stepsAscending', params: {} };
  }
  if (maxPickupKm !== null && maxPickupKm > 0 && steps[steps.length - 1] > maxPickupKm) {
    return { key: 'adminConfigCities.dispatch.errors.stepsAboveMax', params: { max: maxPickupKm } };
  }
  return null;
}

/** Steps stored as a JSON array ("[2,4,6]"); anything else gives []. */
export function parseStepsJson(raw: string | null | undefined): number[] {
  if (!raw) return [];
  try {
    const value: unknown = JSON.parse(raw);
    return Array.isArray(value) ? value.map((v) => Number(v)).filter((n) => Number.isFinite(n)) : [];
  } catch {
    return [];
  }
}

/** Per-vehicle steps stored as a JSON object (`{"BIKE":[2,4,6]}`) to editor rows; anything else gives no rows. */
export function parseVehicleStepsJson(raw: string | null | undefined): VehicleStepsRow[] {
  if (!raw) return [];
  try {
    const value: unknown = JSON.parse(raw);
    if (!value || typeof value !== 'object' || Array.isArray(value)) return [];
    return Object.entries(value as Record<string, unknown>).map(([vehicleType, steps]) => ({
      vehicleType,
      steps: Array.isArray(steps) ? steps.join(', ') : '',
    }));
  } catch {
    return [];
  }
}

/** The first problem of the per-vehicle rows (with the row number), or null. No rows is valid (= use the general steps). */
export function vehicleRowsError(rows: readonly VehicleStepsRow[], maxPickupKm: number | null = null): MessageRef | null {
  const seen = new Set<string>();
  for (const [index, row] of rows.entries()) {
    const type = row.vehicleType.trim().toUpperCase();
    const at = { row: index + 1 };
    if (!type) return { key: 'adminConfigCities.dispatch.errors.vehicleRequired', params: at };
    if (seen.has(type)) return { key: 'adminConfigCities.dispatch.errors.vehicleDuplicate', params: { ...at, vehicle: type } };
    seen.add(type);
    const steps = parseStepsText(row.steps);
    if (steps === null) return { key: 'adminConfigCities.dispatch.errors.stepsNumber', params: at };
    const err = stepsError(steps, maxPickupKm);
    if (err) return { key: 'adminConfigCities.dispatch.errors.vehicleRow', params: { ...at, vehicle: type } };
  }
  return null;
}

/** Editor rows to the JSON object sent to Config (vehicle types upper-cased). Call after {@link vehicleRowsError}. */
export function vehicleRowsToPayload(rows: readonly VehicleStepsRow[]): Record<string, number[]> {
  return Object.fromEntries(rows.map((r) => [r.vehicleType.trim().toUpperCase(), parseStepsText(r.steps) ?? []]));
}

/** Steps as display text ("2 → 4 → 6"). */
export function formatSteps(steps: readonly number[]): string {
  return steps.join(RADIUS_STEPS_SEPARATOR);
}

/** A per-vehicle JSON value as display text ("BIKE: 2 → 4; SUV: 5 → 10"); null when it holds no rows. */
export function formatVehicleSteps(raw: string | null | undefined): string | null {
  const rows = parseVehicleStepsJson(raw);
  if (!rows.length) return null;
  return rows.map((r) => `${r.vehicleType}: ${formatSteps(parseStepsText(r.steps) ?? [])}`).join('; ');
}

/** Effective value of a numeric setting among the rows, or null when absent or not a number. */
export function numericSetting(rows: readonly CitySettingRow[], key: string): number | null {
  const raw = rows.find((r) => r.def.key === key)?.effective;
  if (raw === null || raw === undefined || raw === '') return null;
  const n = Number(raw);
  return Number.isFinite(n) ? n : null;
}

