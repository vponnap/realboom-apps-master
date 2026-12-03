import { TenantApplicationStatus } from '../../shared/models/uam.models';

/** Privilege codes (names in privilege.json) behind each action of an organization's Applications section. */
export const ORGANIZATION_APPLICATION_PRIVILEGES = {
  list: 'ORGANIZATION_APPLICATION_LIST',
  subscribe: 'ORGANIZATION_APPLICATION_SUBSCRIBE',
  update: 'ORGANIZATION_APPLICATION_UPDATE',
  cancel: 'ORGANIZATION_APPLICATION_CANCEL',
} as const;

/** UAM resource path of an organization's applications. */
export const organizationApplicationsPath = (tenantId: string): string => `/organizations/${tenantId}/applications`;

/** Applications fetched to choose from; far more than a platform registers. */
export const APPLICATION_CHOICES_LIMIT = 200;

export const SUSPENDED: TenantApplicationStatus = 'SUSPENDED';
export const ACTIVE: TenantApplicationStatus = 'ACTIVE';
export const CANCELLED: TenantApplicationStatus = 'CANCELLED';
