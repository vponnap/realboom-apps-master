import type { RouStatTone } from 'rou-shared-lib';

/** Role codes are sent to the backend; only the display label (a translation key) varies per language. */
export interface RoleOption {
  value: string;
  labelKey: string;
}

export interface PermissionOption {
  id: string;
  labelKey: string;
}

export const ROLE_OPTIONS: RoleOption[] = [
  { value: 'SUPER_ADMIN', labelKey: 'adminUsers.roles.SUPER_ADMIN' },
  { value: 'MANAGER', labelKey: 'adminUsers.roles.MANAGER' },
  { value: 'ACCOUNTANT', labelKey: 'adminUsers.roles.ACCOUNTANT' },
  { value: 'SUPPORT', labelKey: 'adminUsers.roles.SUPPORT' },
  { value: 'AUDITOR', labelKey: 'adminUsers.roles.AUDITOR' },
];

export const PERMISSIONS_LIST: PermissionOption[] = [
  { id: 'create_delete_roles', labelKey: 'adminUsers.permissions.create_delete_roles' },
  { id: 'approve_drivers', labelKey: 'adminUsers.permissions.approve_drivers' },
  { id: 'approve_vendors', labelKey: 'adminUsers.permissions.approve_vendors' },
  { id: 'view_all_rides', labelKey: 'adminUsers.permissions.view_all_rides' },
  { id: 'manage_fares', labelKey: 'adminUsers.permissions.manage_fares' },
  { id: 'process_payouts', labelKey: 'adminUsers.permissions.process_payouts' },
  { id: 'view_financials', labelKey: 'adminUsers.permissions.view_financials' },
  { id: 'resolve_disputes', labelKey: 'adminUsers.permissions.resolve_disputes' },
  { id: 'send_notifications', labelKey: 'adminUsers.permissions.send_notifications' },
  { id: 'export_reports', labelKey: 'adminUsers.permissions.export_reports' },
  { id: 'system_config', labelKey: 'adminUsers.permissions.system_config' },
  { id: 'manage_onboarding', labelKey: 'adminUsers.permissions.manage_onboarding' },
  { id: 'view_train_ops', labelKey: 'adminUsers.permissions.view_train_ops' },
  { id: 'manage_train_refunds', labelKey: 'adminUsers.permissions.manage_train_refunds' },
  { id: 'manage_train_config', labelKey: 'adminUsers.permissions.manage_train_config' },
  { id: 'review_changes', labelKey: 'adminUsers.permissions.review_changes' },
  { id: 'manage_content', labelKey: 'adminUsers.permissions.manage_content' },
];

export const DEFAULT_PERMISSIONS: Record<string, string[]> = {
  SUPER_ADMIN: PERMISSIONS_LIST.map(p => p.id),
  MANAGER: ['approve_drivers', 'approve_vendors', 'view_all_rides', 'manage_fares', 'view_financials', 'resolve_disputes', 'send_notifications', 'export_reports', 'view_train_ops', 'manage_train_refunds', 'manage_train_config', 'review_changes', 'manage_content'],
  ACCOUNTANT: ['view_all_rides', 'process_payouts', 'view_financials', 'export_reports', 'view_train_ops', 'manage_train_refunds', 'review_changes'],
  SUPPORT: ['view_all_rides', 'resolve_disputes', 'send_notifications', 'view_train_ops'],
  AUDITOR: ['view_all_rides', 'view_financials', 'export_reports', 'view_train_ops', 'review_changes'],
};

export const ADMIN_USERS_PAGE_SIZE_OPTIONS: number[] = [10, 20, 50, 100];

/** Column definition: `key` is the row field, `labelKey` the translated heading. */
export interface AdminUsersColumnDef {
  key: string;
  labelKey: string;
}

export const ADMIN_USERS_TABLE_COLUMNS: readonly AdminUsersColumnDef[] = [
  { key: 'user', labelKey: 'adminUsers.table.user' },
  { key: 'role', labelKey: 'adminUsers.table.role' },
  { key: 'status', labelKey: 'adminUsers.table.status' },
  { key: 'twoFa', labelKey: 'adminUsers.table.twoFa' },
  { key: 'flags', labelKey: 'adminUsers.table.flags' },
  { key: 'lastLoginAt', labelKey: 'adminUsers.table.lastLogin' },
  { key: 'createdAt', labelKey: 'adminUsers.table.created' },
];

export type AdminUsersStatId = 'totalUsers' | 'activeThisPage' | 'twoFaEnabled' | 'superAdmins';

export interface AdminUsersStatTile {
  id: AdminUsersStatId;
  labelKey: string;
  icon: string;
  tone: RouStatTone;
}

/** Headline tiles above the staff list; values are computed from the loaded page. */
export const ADMIN_USERS_STAT_TILES: readonly AdminUsersStatTile[] = [
  { id: 'totalUsers', labelKey: 'adminUsers.stats.totalUsers', icon: 'bi-people-fill', tone: 'blue' },
  { id: 'activeThisPage', labelKey: 'adminUsers.stats.activeThisPage', icon: 'bi-person-check-fill', tone: 'green' },
  { id: 'twoFaEnabled', labelKey: 'adminUsers.stats.twoFaEnabled', icon: 'bi-shield-lock-fill', tone: 'orange' },
  { id: 'superAdmins', labelKey: 'adminUsers.stats.superAdmins', icon: 'bi-star-fill', tone: 'purple' },
];

/** Role code whose holders are counted in the "Super Admins" tile. */
export const SUPER_ADMIN_ROLE = 'SUPER_ADMIN';

/** Privilege (privilege.json) that allows activating/deactivating a staff account from the list. */
export const ADMIN_USER_TOGGLE_STATUS_PRIVILEGE = 'ADMIN_USER_TOGGLE_STATUS';
