/** Wire shape of GET /train/admin/irctc-accounts (read-only; the API never carries a password). */
export interface IrctcAccountAdmin {
  id: number;
  userId: string;
  userName: string | null;
  userPhone: string | null;
  irctcUserLogin: string;
  isPrimary: boolean;
  status: string;
  createdAt: string | null;
  updatedAt: string | null;
}

export type IrctcStatusTab = 'All' | 'Active' | 'Deleted';

export interface IrctcStatusCounts {
  All: number;
  Active: number;
  Deleted: number;
}

export interface IrctcAccountPage {
  items: IrctcAccountAdmin[];
  total: number;
  page: number;
  pageSize: number;
  statusCounts: IrctcStatusCounts;
}

export interface IrctcAccountFilter {
  status: IrctcStatusTab;
  query: string;
}
