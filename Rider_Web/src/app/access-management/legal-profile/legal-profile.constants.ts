/** Whose legal profile a page edits: an organization, any franchise (administrators) or one the signed-in person owns. */
export type LegalProfileSubject = 'organization' | 'franchise' | 'myFranchise';

/** The last segment of the three legal-profile routes (`organizations/:id/legal-profile`, ...). */
export const LEGAL_PROFILE_ROUTE = 'legal-profile';

export const ORGANIZATION_LEGAL_PROFILE_PERMISSION = 'view_organization_legal_profile';
export const FRANCHISE_LEGAL_PROFILE_PERMISSION = 'view_franchise_legal_profile';
export const MY_FRANCHISE_LEGAL_PROFILE_PERMISSION = 'view_my_franchise_legal_profile';

export const ORGANIZATION_LEGAL_PROFILE_SCREEN_KEY = 'access_management.organization_legal_profile';
export const FRANCHISE_LEGAL_PROFILE_SCREEN_KEY = 'access_management.franchise_legal_profile';
export const MY_FRANCHISE_LEGAL_PROFILE_SCREEN_KEY = 'access_management.my_franchise_legal_profile';

/** What each kind of page reads and saves with, where it goes back to, and its words. */
export interface LegalProfileSubjectConfig {
  readPrivilege: string;
  updatePrivilege: string;
  backRoute: string;
  listKey: string;
}

export const LEGAL_PROFILE_SUBJECTS: Readonly<Record<LegalProfileSubject, LegalProfileSubjectConfig>> = {
  organization: {
    readPrivilege: 'ORGANIZATION_LEGAL_PROFILE_READ',
    updatePrivilege: 'ORGANIZATION_LEGAL_PROFILE_UPDATE',
    backRoute: 'organizations',
    listKey: 'nav.items.organizations',
  },
  franchise: {
    readPrivilege: 'FRANCHISE_LEGAL_PROFILE_READ',
    updatePrivilege: 'FRANCHISE_LEGAL_PROFILE_UPDATE',
    backRoute: 'franchises',
    listKey: 'nav.items.franchises',
  },
  myFranchise: {
    readPrivilege: 'FRANCHISE_MINE_LEGAL_PROFILE_READ',
    updatePrivilege: 'FRANCHISE_MINE_LEGAL_PROFILE_UPDATE',
    backRoute: 'my-franchises',
    listKey: 'nav.items.myFranchises',
  },
};

/** HTTP status the services answer when the profile changed since it was read. */
export const LEGAL_PROFILE_STALE_STATUS = 409;

/** Prefix of the message keys the services return for a profile they refuse (translated under legalProfile.errors.*). */
export const LEGAL_PROFILE_ERROR_PREFIX = 'legalProfile.';
