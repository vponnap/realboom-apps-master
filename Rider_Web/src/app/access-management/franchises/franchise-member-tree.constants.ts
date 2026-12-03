/** Agents read per franchise and application each time a branch is opened or "show more" is pressed. */
export const MEMBER_TREE_PAGE_SIZE = 25;

/** Privileges that decide which tree a person sees: every franchise of the organization, or only their own. */
export const MEMBER_TREE_PRIVILEGES = {
  listAllFranchises: 'FRANCHISE_LIST',
  listAdminMembers: 'FRANCHISE_ADMIN_MEMBER_LIST',
  listOwnFranchises: 'FRANCHISE_MINE_LIST',
  listOwnMembers: 'FRANCHISE_MEMBER_LIST',
} as const;
