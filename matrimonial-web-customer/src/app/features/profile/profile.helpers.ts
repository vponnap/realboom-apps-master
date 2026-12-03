import { GeoOption, ProfileDetail, ProfileInput } from './profile.models';
import { RouAmount, rouToAmount } from 'rou-shared-lib';
import { PHOTO_LIMITS } from './profile.constants';

/** Whole years between a date of birth (yyyy-MM-dd) and `now`; null for an unreadable date. */
export function ageOf(dateOfBirth: string | null | undefined, now: Date): number | null {
  const match = /^(\d{4})-(\d{2})-(\d{2})/.exec(dateOfBirth ?? '');
  if (!match) return null;
  const [year, month, day] = [Number(match[1]), Number(match[2]), Number(match[3])];
  let age = now.getFullYear() - year;
  const birthdayPassed = now.getMonth() + 1 > month || (now.getMonth() + 1 === month && now.getDate() >= day);
  if (!birthdayPassed) age -= 1;
  return age >= 0 ? age : null;
}

/** The raw values of the profile form. */
export interface ProfileFormValue {
  fullName: string;
  gender: string;
  dateOfBirth: string;
  maritalStatus: string;
  heightCm: number | null;
  community: string;
  religion: string;
  motherTongue: string;
  education: string;
  profession: string;
  annualIncome: RouAmount | null;
  country: string;
  state: string;
  city: string;
  aboutMe: string;
  diet: string;
  gothram: string;
  nakshatra: string;
  bodyType: string;
  familyType: string;
  familyValues: string;
  createdBy: string;
}

const TEXT_FIELDS = ['community', 'religion', 'motherTongue', 'education', 'profession', 'country', 'state', 'city', 'aboutMe', 'gothram', 'nakshatra'] as const;
const CODE_FIELDS = ['diet', 'bodyType', 'familyType', 'familyValues', 'createdBy'] as const;

/** The request body for the form: trimmed text, and every blank optional field left out rather than sent empty. */
export function toProfileInput(form: ProfileFormValue): ProfileInput {
  const input: Record<string, unknown> = {
    fullName: form.fullName.trim(),
    gender: form.gender,
    dateOfBirth: form.dateOfBirth,
    maritalStatus: form.maritalStatus,
  };
  if (form.heightCm !== null && form.heightCm !== undefined) input['heightCm'] = form.heightCm;
  const income = rouToAmount(form.annualIncome);
  if (income) input['annualIncome'] = income;
  for (const key of TEXT_FIELDS) {
    const value = form[key].trim();
    if (value) input[key] = value;
  }
  for (const key of CODE_FIELDS) {
    if (form[key]) input[key] = form[key];
  }
  return input as unknown as ProfileInput;
}

/** The form's initial values for an existing profile (missing optional values become blank). */
export function toFormValue(profile: ProfileDetail): ProfileFormValue {
  const text = (value: string | null | undefined): string => value ?? '';
  return {
    fullName: profile.fullName,
    gender: profile.gender,
    dateOfBirth: profile.dateOfBirth,
    maritalStatus: profile.maritalStatus,
    heightCm: profile.heightCm ?? null,
    community: text(profile.community),
    religion: text(profile.religion),
    motherTongue: text(profile.motherTongue),
    education: text(profile.education),
    profession: text(profile.profession),
    annualIncome: rouToAmount(profile.annualIncome),
    country: text(profile.country),
    state: text(profile.state),
    city: text(profile.city),
    aboutMe: text(profile.aboutMe),
    diet: text(profile.diet),
    gothram: text(profile.gothram),
    nakshatra: text(profile.nakshatra),
    bodyType: text(profile.bodyType),
    familyType: text(profile.familyType),
    familyValues: text(profile.familyValues),
    createdBy: text(profile.createdBy),
  };
}

/** Why a chosen photo cannot be uploaded, as a translation key; null when it is fine. */
export function photoProblemKey(file: { type: string; size: number }, currentCount: number): string | null {
  if (currentCount >= PHOTO_LIMITS.maxCount) return 'customerApp.profile.photos.errors.tooMany';
  if (!(PHOTO_LIMITS.types as readonly string[]).includes(file.type)) return 'customerApp.profile.photos.errors.type';
  if (file.size > PHOTO_LIMITS.maxBytes) return 'customerApp.profile.photos.errors.size';
  return null;
}

/** The options that have a parent, trimmed and de-duplicated per parent. */
export function toGeoOptions(options: readonly { value: string; parentValue?: string | null }[]): GeoOption[] {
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

/** The names of the options under a parent (ignoring case and spaces); nothing for a parent that is blank or not listed. */
export function optionsUnder(options: readonly GeoOption[], parent: string | null | undefined): string[] {
  const wanted = (parent ?? '').trim().toLowerCase();
  return wanted ? options.filter((option) => option.parent.toLowerCase() === wanted).map((option) => option.value) : [];
}
