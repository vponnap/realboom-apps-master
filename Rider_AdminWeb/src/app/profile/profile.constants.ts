/** Maps backend role codes to translation keys (display label only). */
export const ROLE_LABEL_KEYS: Record<string, string> = {
  SUPER_ADMIN: 'adminProfile.roles.superAdmin',
  MANAGER: 'adminProfile.roles.manager',
  ACCOUNTANT: 'adminProfile.roles.accountant',
  SUPPORT: 'adminProfile.roles.support',
  AUDITOR: 'adminProfile.roles.auditor',
};

export const PERMISSION_MAP: Record<string, string[]> = {
  manage_roles: ['SUPER_ADMIN'],
  approve_drivers: ['SUPER_ADMIN', 'MANAGER'],
  approve_vendors: ['SUPER_ADMIN', 'MANAGER'],
  manage_fares: ['SUPER_ADMIN', 'MANAGER'],
  process_payouts: ['SUPER_ADMIN', 'ACCOUNTANT'],
  view_financials: ['SUPER_ADMIN', 'MANAGER', 'ACCOUNTANT'],
  resolve_disputes: ['SUPER_ADMIN', 'MANAGER', 'SUPPORT'],
  send_notifications: ['SUPER_ADMIN', 'MANAGER', 'SUPPORT'],
  export_reports: ['SUPER_ADMIN', 'MANAGER', 'ACCOUNTANT'],
  system_config: ['SUPER_ADMIN'],
  audit_logs: ['SUPER_ADMIN', 'AUDITOR'],
  view_train_ops: ['SUPER_ADMIN', 'MANAGER', 'ACCOUNTANT', 'SUPPORT', 'AUDITOR'],
  manage_train_refunds: ['SUPER_ADMIN', 'MANAGER', 'ACCOUNTANT'],
  manage_train_config: ['SUPER_ADMIN', 'MANAGER'],
  review_changes: ['SUPER_ADMIN', 'MANAGER', 'ACCOUNTANT', 'AUDITOR'],
  manage_content: ['SUPER_ADMIN', 'MANAGER'],
};

/** Permission code -> translation key for its display label. */
export const PERMISSION_LABEL_KEYS: Record<string, string> = {
  manage_roles: 'adminProfile.permissions.manageRoles',
  approve_drivers: 'adminProfile.permissions.approveDrivers',
  approve_vendors: 'adminProfile.permissions.approveVendors',
  manage_fares: 'adminProfile.permissions.manageFares',
  process_payouts: 'adminProfile.permissions.processPayouts',
  view_financials: 'adminProfile.permissions.viewFinancials',
  resolve_disputes: 'adminProfile.permissions.resolveDisputes',
  send_notifications: 'adminProfile.permissions.sendNotifications',
  export_reports: 'adminProfile.permissions.exportReports',
  system_config: 'adminProfile.permissions.systemConfig',
  audit_logs: 'adminProfile.permissions.auditLogs',
  view_train_ops: 'adminProfile.permissions.viewTrainOps',
  manage_train_refunds: 'adminProfile.permissions.manageTrainRefunds',
  manage_train_config: 'adminProfile.permissions.manageTrainConfig',
  review_changes: 'adminProfile.permissions.reviewChanges',
  manage_content: 'adminProfile.permissions.manageContent',
};

export const VALID_THEME_IDS: readonly string[] = ['light', 'dark', 'ocean', 'forest', 'royal', 'rose', 'sunset', 'arctic', 'graphite', 'obsidian', 'indigo'];

export interface ThemeOption {
  id: string;
  nameKey: string;
  modeKey: string;
  surface: string;
  bar: string;
  sidebar: string;
  accent: string;
  cardBg: string;
  cardBorder: string;
  active: boolean;
}

export const THEME_OPTIONS: ThemeOption[] = [
  { id: 'light', nameKey: 'adminProfile.themes.light', modeKey: 'adminProfile.themeModes.light', surface: '#f0f4ff', bar: '#ffffff', sidebar: '#0B6E4F', accent: '#D4A017', cardBg: 'rgba(255,255,255,0.9)', cardBorder: 'rgba(11, 110, 79,0.1)', active: false },
  { id: 'dark', nameKey: 'adminProfile.themes.dark', modeKey: 'adminProfile.themeModes.dark', surface: '#0c1428', bar: '#111c35', sidebar: '#001029', accent: '#D4A017', cardBg: 'rgba(22,33,62,0.96)', cardBorder: 'rgba(255,255,255,0.07)', active: false },
  { id: 'ocean', nameKey: 'adminProfile.themes.ocean', modeKey: 'adminProfile.themeModes.light', surface: '#e0f2fe', bar: '#ffffff', sidebar: '#0369a1', accent: '#0284c7', cardBg: 'rgba(255,255,255,0.93)', cardBorder: 'rgba(3,105,161,0.1)', active: false },
  { id: 'forest', nameKey: 'adminProfile.themes.forest', modeKey: 'adminProfile.themeModes.light', surface: '#dcfce7', bar: '#ffffff', sidebar: '#166534', accent: '#16a34a', cardBg: 'rgba(255,255,255,0.93)', cardBorder: 'rgba(22,101,52,0.1)', active: false },
  { id: 'royal', nameKey: 'adminProfile.themes.royal', modeKey: 'adminProfile.themeModes.light', surface: '#f5f3ff', bar: '#ffffff', sidebar: '#5b21b6', accent: '#7c3aed', cardBg: 'rgba(255,255,255,0.93)', cardBorder: 'rgba(109, 40, 217,0.1)', active: false },
  { id: 'rose', nameKey: 'adminProfile.themes.rose', modeKey: 'adminProfile.themeModes.light', surface: '#fff1f2', bar: '#ffffff', sidebar: '#9f1239', accent: '#e11d48', cardBg: 'rgba(255,255,255,0.93)', cardBorder: 'rgba(190, 18, 60,0.1)', active: false },
  { id: 'sunset', nameKey: 'adminProfile.themes.sunset', modeKey: 'adminProfile.themeModes.light', surface: '#fff7ed', bar: '#ffffff', sidebar: '#9a3412', accent: '#f97316', cardBg: 'rgba(255,255,255,0.93)', cardBorder: 'rgba(194, 65, 12,0.1)', active: false },
  { id: 'arctic', nameKey: 'adminProfile.themes.arctic', modeKey: 'adminProfile.themeModes.light', surface: '#f0fdfa', bar: '#ffffff', sidebar: '#0f766e', accent: '#14b8a6', cardBg: 'rgba(255,255,255,0.93)', cardBorder: 'rgba(15, 118, 110,0.1)', active: false },
  { id: 'graphite', nameKey: 'adminProfile.themes.graphite', modeKey: 'adminProfile.themeModes.dark', surface: '#0b0f14', bar: '#111a24', sidebar: '#111827', accent: '#22d3ee', cardBg: 'rgba(24,31,40,0.96)', cardBorder: 'rgba(255,255,255,0.07)', active: false },
  { id: 'obsidian', nameKey: 'adminProfile.themes.obsidian', modeKey: 'adminProfile.themeModes.dark', surface: '#0a0a0a', bar: '#161616', sidebar: '#1a1a1a', accent: '#D4A017', cardBg: 'rgba(24,24,24,0.96)', cardBorder: 'rgba(255,255,255,0.07)', active: false },
  { id: 'indigo', nameKey: 'adminProfile.themes.indigo', modeKey: 'adminProfile.themeModes.dark', surface: '#0b1026', bar: '#141a3d', sidebar: '#1e1b4b', accent: '#818cf8', cardBg: 'rgba(26,32,72,0.96)', cardBorder: 'rgba(255,255,255,0.07)', active: false },
  { id: 'pasupu', nameKey: 'adminProfile.themes.pasupu', modeKey: 'adminProfile.themeModes.light', surface: '#FFFBF3', bar: '#ffffff', sidebar: '#A31621', accent: '#E8A33D', cardBg: 'rgba(255,255,255,0.96)', cardBorder: 'rgba(163,22,33,0.10)', active: false },
  { id: 'pasupu-dark', nameKey: 'adminProfile.themes.pasupuDark', modeKey: 'adminProfile.themeModes.dark', surface: '#1A0E10', bar: '#241318', sidebar: '#7A0F18', accent: '#E8A33D', cardBg: 'rgba(36,19,24,0.96)', cardBorder: 'rgba(255,255,255,0.08)', active: false },
];
