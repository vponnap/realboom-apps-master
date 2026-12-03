import { PREFERENCE_LIST_SEPARATOR } from './settings.constants';
import { RouAmount, rouToAmount } from 'rou-shared-lib';
import { PartnerPreferenceData } from './settings.models';

/** "a, b ,, c" -> ["a", "b", "c"]: a typed list without blanks or repeats. */
export function parseList(text: string): string[] {
  const seen = new Set<string>();
  for (const part of text.split(PREFERENCE_LIST_SEPARATOR)) {
    const value = part.trim();
    if (value) seen.add(value);
  }
  return [...seen];
}

/** ["a", "b"] -> "a, b" for the text box. */
export function joinList(values: readonly string[] | null | undefined): string {
  return (values ?? []).join(`${PREFERENCE_LIST_SEPARATOR} `);
}

/** The typed list with `value` added: a value already there (any letter case) is not added twice, a blank one is ignored. */
export function addToList(text: string, value: string): string {
  const chosen = parseList(text);
  const wanted = value.trim();
  if (!wanted || chosen.some((c) => c.toLowerCase() === wanted.toLowerCase())) return joinList(chosen);
  return joinList([...chosen, wanted]);
}

/** The values of the preferences form. */
export interface PreferenceFormValue {
  minAge: number | null;
  maxAge: number | null;
  minHeightCm: number | null;
  maxHeightCm: number | null;
  minAnnualIncome: RouAmount | null;
  maxAnnualIncome: RouAmount | null;
  communities: string;
  locations: string;
  education: string;
  professions: string;
  diets: string[];
  maritalStatuses: string[];
}

/** The request body: empty ranges and lists are sent as absent, so "no preference" is stored as no preference. */
export function toPreferenceInput(form: PreferenceFormValue): PartnerPreferenceData {
  const list = (text: string): string[] | undefined => {
    const values = parseList(text);
    return values.length > 0 ? values : undefined;
  };
  const codes = <T extends string>(values: readonly string[]): T[] | undefined => (values.length > 0 ? (values as T[]) : undefined);
  const input: Record<string, unknown> = {
    minAge: form.minAge ?? undefined,
    maxAge: form.maxAge ?? undefined,
    minHeightCm: form.minHeightCm ?? undefined,
    maxHeightCm: form.maxHeightCm ?? undefined,
    minAnnualIncome: rouToAmount(form.minAnnualIncome) ?? undefined,
    maxAnnualIncome: rouToAmount(form.maxAnnualIncome) ?? undefined,
    preferredCommunities: list(form.communities),
    preferredLocations: list(form.locations),
    preferredEducation: list(form.education),
    preferredProfessions: list(form.professions),
    preferredDiets: codes(form.diets),
    preferredMaritalStatuses: codes(form.maritalStatuses),
  };
  for (const key of Object.keys(input)) if (input[key] === undefined) delete input[key];
  return input as PartnerPreferenceData;
}

/** The form's values for stored preferences (nothing stored gives a blank form). */
export function toPreferenceForm(data: PartnerPreferenceData | null): PreferenceFormValue {
  return {
    minAge: data?.minAge ?? null,
    maxAge: data?.maxAge ?? null,
    minHeightCm: data?.minHeightCm ?? null,
    maxHeightCm: data?.maxHeightCm ?? null,
    minAnnualIncome: rouToAmount(data?.minAnnualIncome),
    maxAnnualIncome: rouToAmount(data?.maxAnnualIncome),
    communities: joinList(data?.preferredCommunities),
    locations: joinList(data?.preferredLocations),
    education: joinList(data?.preferredEducation),
    professions: joinList(data?.preferredProfessions),
    diets: [...(data?.preferredDiets ?? [])],
    maritalStatuses: [...(data?.preferredMaritalStatuses ?? [])],
  };
}

/** Adds or removes a code from a chosen set (a checkbox group), returning a new array. */
export function toggleCode(chosen: readonly string[], code: string, on: boolean): string[] {
  const without = chosen.filter((c) => c !== code);
  return on ? [...without, code] : without;
}
