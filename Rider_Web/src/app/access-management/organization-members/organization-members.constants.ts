/** Privilege codes (names in privilege.json) behind each action of an organization's Members section. */
export const ORGANIZATION_MEMBER_PRIVILEGES = {
  list: 'ORGANIZATION_MEMBER_LIST',
  add: 'ORGANIZATION_MEMBER_ADD',
  update: 'ORGANIZATION_MEMBER_UPDATE',
} as const;

/** UAM resource path of an organization's members. */
export const organizationMembersPath = (tenantId: string): string => `/organizations/${tenantId}/members`;

export const MEMBERS_PAGE_SIZE = 10;
/** Accounts offered per search when adding a member. */
