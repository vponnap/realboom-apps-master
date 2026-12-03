import { RouAmount } from 'rou-shared-lib';

export interface User {
  id: string;
  role: string;
  email?: string;
  name?: string;
  avatarUrl?: string;
  mustChangePassword: boolean;
  totpEnabled: boolean;
}

export interface LoginResponse {
  userId: string;
  accessToken: string;
  refreshToken: string;
  role: string;
  email: string;
  fullName: string;
  forcePasswordChange: boolean;
}

export interface Driver {
  id: string;
  name: string;
  phone: string;
  email?: string;
  status: string;
  vehicle_type?: string;
  city?: string;
  created_at?: string;
  documents?: any[];
  bgv_status?: string;
  vendor_id?: string;
}

export interface Vendor {
  id: string;
  name: string;
  phone: string;
  email?: string;
  status: string;
  city?: string;
  gstin?: string;
  pan?: string;
  created_at?: string;
  documents?: any[];
}

export interface Ride {
  id: string;
  status: string;
  driver_id?: string;
  customer_name?: string;
  customer_phone?: string;
  pickup_address?: string;
  drop_address?: string;
  vehicle_type?: string;
  city?: string;
  /** { code, value } (money stage 3). */
  fare?: RouAmount | null;
  created_at?: string;
  completed_at?: string;
  distance_km?: number;
}

export interface Vehicle {
  id: string;
  registration_number: string;
  model?: string;
  vehicle_type?: string;
  status?: string;
  driver_id?: string;
  driver_name?: string;
  city?: string;
  last_maintenance?: string;
  created_at?: string;
}

export interface SupportTicket {
  id: string;
  subject: string;
  status: string;
  priority?: string;
  ride_id?: string;
  driver_id?: string;
  customer_id?: string;
  created_at?: string;
  updated_at?: string;
  messages?: TicketMessage[];
}

export interface TicketMessage {
  id: string;
  sender: string;
  message: string;
  created_at: string;
}

export interface FareConfig {
  /** Money is { code, value } (money stage 3); AdminAPI sends the per-km / per-minute rates as amounts too. */
  base_fare: RouAmount | null;
  per_km_rate: RouAmount | null;
  per_minute_rate?: RouAmount | null;
  minimum_fare: RouAmount | null;
  surge_multiplier?: number;
  vehicle_type?: string;
}

export interface DashboardSummary {
  total_drivers?: number;
  active_drivers?: number;
  pending_drivers?: number;
  total_vendors?: number;
  active_rides?: number;
  completed_rides_today?: number;
  revenue_today?: RouAmount | null;
  open_tickets?: number;
}

export interface AdminUser {
  id: string;
  email: string;
  role: string;
  is_active: boolean;
  created_at?: string;
}

export interface AuditLog {
  id: string;
  action: string;
  actor: string;
  target?: string;
  details?: any;
  ip_address?: string;
  created_at: string;
}

export interface Notification {
  id: string;
  title: string;
  body: string;
  target?: string;
  status?: string;
  created_at?: string;
}

export interface Pagination<T> {
  items: T[];
  total: number;
  page: number;
  limit: number;
}

export type InAppNotificationType =
  | 'DRIVER_REGISTERED' | 'DRIVER_KYC_SUBMITTED' | 'DRIVER_APPROVED'
  | 'DRIVER_REJECTED' | 'DRIVER_SUSPENDED'
  | 'VENDOR_REGISTERED' | 'VENDOR_KYC_SUBMITTED' | 'VENDOR_APPROVED' | 'VENDOR_REJECTED'
  | 'SUPPORT_TICKET_OPENED' | 'SUPPORT_TICKET_ASSIGNED'
  | 'PAYOUT_BATCH_INITIATED' | 'PAYOUT_BATCH_COMPLETED'
  | 'REFUND_REQUESTED' | 'SYSTEM_ALERT';

export interface InAppNotification {
  id: string;
  adminUserId: string;
  title: string;
  message: string;
  type: InAppNotificationType;
  referenceId?: string;
  referenceType?: string;
  read: boolean;
  metadata?: Record<string, unknown>;
  createdAt: string;
}

export interface InAppNotificationPage {
  content: InAppNotification[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
  last: boolean;
}
