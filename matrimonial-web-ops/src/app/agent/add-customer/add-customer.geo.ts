import { RouOnboardingAnswers, RouOnboardingStep } from 'rou-shared-lib';

import { PlatformConfigOption } from '../../shared/models/models';
import { ADD_CUSTOMER_FIELD_LIMITS, ADD_CUSTOMER_GEO_FIELDS } from './add-customer.constants';

/** One state or city of the reference lists with the country or state it sits under. */
export interface GeoOption {
  value: string;
  parent: string;
}

/** The reference lists the where-you-live fields read. */
export interface GeoOptions {
  states: GeoOption[];
  cities: GeoOption[];
}

export const NO_GEO_OPTIONS: GeoOptions = { states: [], cities: [] };

/** The options of a read list that sit under a parent, de-duplicated and in the order Ops set. */
export function toGeoOptions(options: readonly PlatformConfigOption[]): GeoOption[] {
  const seen = new Set<string>();
  const result: GeoOption[] = [];
  for (const option of options) {
    const value = option.value.trim();
    const parent = (option.parentValue ?? '').trim();
    const key = `${parent.toLowerCase()}|${value.toLowerCase()}`;
    if (value && parent && !seen.has(key)) {
      seen.add(key);
      result.push({ value, parent });
    }
  }
  return result;
}

function under(options: readonly GeoOption[], parent: unknown): string[] {
  if (typeof parent !== 'string' || !parent.trim()) return [];
  const wanted = parent.trim().toLowerCase();
  return options.filter((option) => option.parent.toLowerCase() === wanted).map((option) => option.value);
}

/**
 * The state and city suggestions for the answers so far: states of the chosen country, cities of the chosen state.
 * Nothing is suggested until the parent is answered (or when it is a value that is not in the lists), so an unlisted
 * country or state simply leaves the field as free text.
 */
export function geoSuggestions(answers: RouOnboardingAnswers, geo: GeoOptions): Record<string, readonly string[]> {
  return {
    [ADD_CUSTOMER_GEO_FIELDS.state]: under(geo.states, answers[ADD_CUSTOMER_GEO_FIELDS.country]),
    [ADD_CUSTOMER_GEO_FIELDS.city]: under(geo.cities, answers[ADD_CUSTOMER_GEO_FIELDS.state]),
  };
}

/** The steps with the configured numeric limits (for example the height range) applied to the fields that have one. */
export function applyFieldLimits(steps: readonly RouOnboardingStep[]): RouOnboardingStep[] {
  return steps.map((step) => ({
    ...step,
    fields: step.fields.map((field) => {
      const limit = ADD_CUSTOMER_FIELD_LIMITS[field.key];
      return limit ? { ...field, minValue: limit.min, maxValue: limit.max } : field;
    }),
  }));
}
