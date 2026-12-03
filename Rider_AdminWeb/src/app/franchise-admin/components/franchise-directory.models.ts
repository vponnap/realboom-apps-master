/** One application of a franchise as `GET /franchise` lists it; only what the pickers show is read. */
export interface FranchiseApplicationSummary {
  applicationCode: string;
  locationName?: string | null;
}

/** A franchise as `GET /franchise` (the administrator's list of every franchise) returns it; only what the pickers need. */
export interface FranchiseSummary {
  unitId: string;
  code: string;
  status?: string | null;
  applications?: FranchiseApplicationSummary[] | null;
}

/** A franchise as the pickers offer it: the id the forms keep, and the text the reader sees (code, state when not active, applications and places). */
export interface FranchiseOption {
  unitId: string;
  code: string;
  label: string;
}

/** Where the list of franchises stands: not asked yet, being read, read, or it could not be read (no access, or the service is down). */
export type FranchiseDirectoryState = 'idle' | 'loading' | 'ready' | 'failed';
