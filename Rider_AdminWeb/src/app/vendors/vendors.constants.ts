/**
 * Config for the Vendors screen and its detail dialog. Labels are `adminVendors.*` translation keys
 * (see src/assets/i18n/{lang}.json); status codes / document ids are API values and stay untouched.
 */

export const STATUS_BADGE: Record<string, string> = {
  pending_review: 'badge-warning',
  approved: 'badge-success',
  rejected: 'badge-danger',
  suspended: 'badge-danger',
};

/** Lower-cased vendor status code -> display label key. */
export const VENDOR_STATUS_LABEL_KEYS: Readonly<Record<string, string>> = {
  pending_review: 'adminVendors.status.pendingReview',
  approved: 'adminVendors.status.approved',
  rejected: 'adminVendors.status.rejected',
  suspended: 'adminVendors.status.suspended',
};

/** A table column: `key` is the dot-path into the row, `labelKey` the heading's translation key. */
export interface VendorColumnDef {
  key: string;
  labelKey: string;
}

export const VENDOR_TABLE_COLUMNS: readonly VendorColumnDef[] = [
  { key: 'business_name', labelKey: 'adminVendors.table.business' },
  { key: 'owner_name', labelKey: 'adminVendors.table.owner' },
  { key: 'phone', labelKey: 'adminVendors.table.contact' },
  { key: 'city', labelKey: 'adminVendors.table.city' },
  { key: 'total_vehicles', labelKey: 'adminVendors.table.vehicles' },
  { key: 'driver_count', labelKey: 'adminVendors.table.drivers' },
  { key: 'total_earnings', labelKey: 'adminVendors.table.earningsMtd' },
  { key: 'status', labelKey: 'adminVendors.table.status' },
];

export type VendorSortColumn = 'business' | 'city' | 'vehicles' | 'drivers' | 'earnings';

export interface VendorSortOption {
  value: VendorSortColumn;
  labelKey: string;
}

/** Client-side sort choices offered above the table (the lib table has no sortable headings). */
export const VENDOR_SORT_OPTIONS: readonly VendorSortOption[] = [
  { value: 'business', labelKey: 'adminVendors.table.business' },
  { value: 'city', labelKey: 'adminVendors.table.city' },
  { value: 'vehicles', labelKey: 'adminVendors.table.vehicles' },
  { value: 'drivers', labelKey: 'adminVendors.table.drivers' },
  { value: 'earnings', labelKey: 'adminVendors.table.earningsMtd' },
];

export const VENDOR_PAGE_SIZE_OPTIONS: readonly number[] = [10, 20, 50, 100];

export type VendorStatTone = 'blue' | 'purple' | 'orange' | 'green';

export interface VendorStatTile {
  labelKey: string;
  icon: string;
  tone: VendorStatTone;
}

/** Headline tiles, in order: total on this tab, pending review, approved vehicles, approved drivers. */
export const VENDOR_STAT_TILES: readonly VendorStatTile[] = [
  { labelKey: 'adminVendors.stats.totalThisTab', icon: 'bi-building-fill', tone: 'blue' },
  { labelKey: 'adminVendors.stats.pendingReview', icon: 'bi-hourglass-split', tone: 'orange' },
  { labelKey: 'adminVendors.stats.vehiclesApproved', icon: 'bi-truck-front-fill', tone: 'green' },
  { labelKey: 'adminVendors.stats.driversApproved', icon: 'bi-person-badge-fill', tone: 'purple' },
];

export interface VendorDocumentType {
  id: string;
  labelKey: string;
}

/** Vendor business documents, filed in Rider_DMS as vendor-<id> under the vendor id by the
 *  vendor documents page; each row's <rou-doc-upload autoLoad> reads its document back. */
export const VENDOR_DOCUMENT_TYPES: ReadonlyArray<VendorDocumentType> = [
  { id: 'gst_cert', labelKey: 'adminVendors.detail.docs.gstCert' },
  { id: 'pan_card', labelKey: 'adminVendors.detail.docs.panCard' },
  { id: 'trade_licence', labelKey: 'adminVendors.detail.docs.tradeLicence' },
  { id: 'cancelled_cheque', labelKey: 'adminVendors.detail.docs.cancelledCheque' },
  { id: 'fleet_agreement', labelKey: 'adminVendors.detail.docs.fleetAgreement' },
];
