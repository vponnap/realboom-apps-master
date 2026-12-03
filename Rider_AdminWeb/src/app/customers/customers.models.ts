/** One customer as Rider_CustomerService's admin API returns it (`AdminCustomerResponse`). */
export interface AdminCustomer {
  id: string;
  name: string | null;
  phoneNumber: string | null;
  email: string | null;
  city: string | null;
  /** ACTIVE, SUSPENDED or BANNED. */
  status: string;
  suspendedUntil: string | null;
  suspensionReason: string | null;
  suspendedBy: string | null;
  createdAt: string | null;
  updatedAt: string | null;
}

/** Raw page of the admin list (`AdminCustomerPage`); `currentPage` is zero-based. */
export interface AdminCustomerPage {
  content: AdminCustomer[];
  totalElements: number;
  totalPages: number;
  currentPage: number;
  pageSize: number;
}

export interface BlockCustomerBody {
  reason: string;
  /** ISO instant the block ends; omitted to block until an admin unblocks. */
  until?: string;
}

/** Customer counts by status (`AdminCustomerStatsResponse`); `monthly` is not shown on this screen. */
export interface AdminCustomerStats {
  total: number;
  active: number;
  suspended: number;
  banned: number;
}

export interface UnblockCustomerBody {
  reason: string;
}
