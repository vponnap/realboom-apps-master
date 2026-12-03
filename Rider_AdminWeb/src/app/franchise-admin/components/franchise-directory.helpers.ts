import { FranchiseOption, FranchiseSummary } from './franchise-directory.models';

/** The franchises a label spells out application by application before it says "and more". */
export const FRANCHISE_LABEL_APPLICATIONS = 2;

/** The status that needs no mention in a label. */
const ACTIVE = 'ACTIVE';

/**
 * What the reader sees for a franchise: its code, then its state when it is not active (a suspended or closed franchise looks
 * different from a live one), then the applications it has and the place each covers ("RBM-00002 · PASUPU @ Guntur").
 * Data (codes, place names) is shown as it is.
 */
export function franchiseOptionLabel(franchise: FranchiseSummary): string {
  const parts: string[] = [franchise.code];
  if (franchise.status && franchise.status.toUpperCase() !== ACTIVE) {
    parts.push(franchise.status.toLowerCase());
  }
  const applications = (franchise.applications ?? []).filter((application) => !!application.applicationCode);
  const shown = applications.slice(0, FRANCHISE_LABEL_APPLICATIONS).map((application) =>
    application.locationName ? `${application.applicationCode} @ ${application.locationName}` : application.applicationCode);
  const more = applications.length - shown.length;
  if (shown.length > 0) {
    parts.push(more > 0 ? `${shown.join(', ')} +${more}` : shown.join(', '));
  }
  return parts.join(' · ');
}

/** The options for the franchises that have an id and a code, ordered by code so the list reads the same every time. */
export function toFranchiseOptions(franchises: readonly FranchiseSummary[] | null | undefined): FranchiseOption[] {
  return (franchises ?? [])
    .filter((franchise) => !!franchise.unitId && !!franchise.code)
    .map((franchise) => ({ unitId: franchise.unitId, code: franchise.code, label: franchiseOptionLabel(franchise) }))
    .sort((a, b) => a.code.localeCompare(b.code));
}
