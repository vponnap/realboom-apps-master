import { RouCommonTableColumn } from 'rou-shared-lib';

import { RmAssignment } from '../shared/models/models';
import { cellDate, cellDateTime } from '../shared/utils/table-cells';

/** Resolves a translation key (TranslateService.instant) - a function type so these constants stay framework-free. */
export type RmCasesTranslate = (key: string, params?: Record<string, unknown>) => string;

const NS = 'matrimonyOps.rmCases';

/** Most people the assign/reassign pickers ask UAM for (UAM caps a directory answer at 100). */
export const RM_STAFF_PICKER_LIMIT = 100;

/**
 * The UAM role whose holders can be given a profile as their relationship manager. Roles are created in UAM
 * (Access Management), so this is the code of the role an admin makes for relationship managers.
 */
export const RM_STAFF_ROLE_CODE = 'MATRIMONY_RM';

/** Picker value meaning "let the workflow allocate a relationship manager" (never a real user id). */
export const RM_AUTO_ALLOCATE = '__auto__';

export const RM_CASES_EMPTY_MESSAGE_KEY = `${NS}.empty`;

/** Translation keys for the page's messages, toasts and the reassign confirmation. */
export const RM_CASES_TEXT_KEYS = {
  loadFailed: `${NS}.loadFailed`,
  assigned: `${NS}.toast.assigned`,
  assignFailed: `${NS}.toast.assignFailed`,
  autoRequested: `${NS}.toast.autoRequested`,
  reassigned: `${NS}.toast.reassigned`,
  reassignFailed: `${NS}.toast.reassignFailed`,
  confirmReassignTitle: `${NS}.confirmReassign.title`,
  confirmReassignMessage: `${NS}.confirmReassign.message`,
  confirmReassignLabel: `${NS}.confirmReassign.confirmLabel`,
} as const;

/** Column headings are resolved for the active language by `createRmCasesColumns`. */
export function createRmCasesColumns(t: RmCasesTranslate): RouCommonTableColumn<RmAssignment>[] {
  return [
    { key: 'profileFullName', label: t(`${NS}.columns.profile`) },
    { key: 'assignedAt', label: t(`${NS}.columns.assigned`), render: (rmCase) => cellDate(rmCase.assignedAt) },
    { key: 'updatedAt', label: t(`${NS}.columns.lastUpdated`), render: (rmCase) => cellDateTime(rmCase.updatedAt) },
  ];
}

/** Privilege codes (privilege.json) that unlock the actions on the RM cases screen. */
export const RM_CASES_PRIVILEGES = {
  /** PUT /ops/profiles/{profileId}/rm-assignment - assign and reassign. */
  assign: 'MATRIMONY_PROFILE_RM_ASSIGNMENT_UPDATE',
  /** GET /api/v1/uam/directory/users - UAM's narrow staff lookup that feeds the assign / reassign pickers. */
  staffDirectory: 'USER_DIRECTORY_LIST',
  noteList: 'MATRIMONY_PROFILE_RM_NOTE_LIST',
  noteCreate: 'MATRIMONY_PROFILE_RM_NOTE_CREATE',
} as const;

/** Any one of these makes the row-actions column worth showing. */
export const RM_CASES_ROW_ACTION_PRIVILEGES: readonly string[] = [
  RM_CASES_PRIVILEGES.assign,
  RM_CASES_PRIVILEGES.noteList,
  RM_CASES_PRIVILEGES.noteCreate,
];
