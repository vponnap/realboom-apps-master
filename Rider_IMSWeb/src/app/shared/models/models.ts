// Field-for-field mirrors of the IMS backend DTOs (source of truth: Rider_IMS
// src/main/java/com/railcab/ims/{item,location,ledger,legalentity}/*.java). Phase 1 scope only:
// Item, Location, Ledger, LegalEntity. See shared/models/enums.ts for the enum types referenced.

import {
  BucketStatus, HazmatClass, ItemStatus, ItemType, LocationLevel, LocationStatus, LocationType,
  MixingRule, OwnershipType, ReceiptSourceType, ReceiptState, SystemBucket, TemperatureBand,
  TrackingMode, TransferPriceMethod, TransferState,
} from './enums';

export interface AuditInfo {
  createdBy: string;
  createdAt: string;
  updatedBy: string;
  updatedAt: string;
}

export interface PageResult<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

// ---- Item master (ITM) ----

export interface Item {
  id: string;
  sku: string;
  description: string;
  itemType: ItemType;
  status: ItemStatus;
  baseUom: string;
  trackingMode: TrackingMode;
  perishable: boolean;
  shelfLifeDays: number | null;
  categoryId: string | null;
  hazmatClass: HazmatClass;
  temperatureBand: TemperatureBand;
  version: number;
  audit: AuditInfo;
}

export interface CreateItemRequest {
  sku: string;
  description: string;
  itemType: ItemType;
  baseUom: string;
  trackingMode: TrackingMode;
  perishable: boolean;
  shelfLifeDays: number | null;
  categoryId: string | null;
  hazmatClass: HazmatClass;
  temperatureBand: TemperatureBand;
}

export interface UpdateItemRequest {
  description: string;
  baseUom: string;
  trackingMode: TrackingMode;
  perishable: boolean;
  shelfLifeDays: number | null;
  categoryId: string | null;
  hazmatClass: HazmatClass;
  temperatureBand: TemperatureBand;
}

export interface ReasonedActionRequest {
  reason: string;
  override: boolean;
}

// ---- Locations / Sites (LOC) ----

export interface Location {
  id: string;
  siteId: string;
  parentId: string | null;
  code: string;
  name: string;
  level: LocationLevel;
  locationType: LocationType;
  pickSequence: number | null;
  capacityWeight: number | null;
  capacityVolume: number | null;
  mixingRule: MixingRule;
  temperatureBand: TemperatureBand;
  hazmatAllowed: HazmatClass[];
  pickable: boolean;
  countable: boolean;
  status: LocationStatus;
  owningEntityId: string | null;
  timezone: string | null;
  version: number;
  audit: AuditInfo;
}

export interface CreateSiteRequest {
  code: string;
  name: string;
  legalEntityId: string;
  timezone: string;
}

export interface CreateChildLocationRequest {
  parentId: string;
  code: string;
  name: string;
  level: LocationLevel;
  locationType: LocationType;
  pickSequence: number | null;
  capacityWeight: number | null;
  capacityVolume: number | null;
  mixingRule: MixingRule;
  temperatureBand: TemperatureBand;
  hazmatAllowed: HazmatClass[];
  pickable: boolean;
  countable: boolean;
}

export type LocationStatusAction = 'BLOCK' | 'UNBLOCK' | 'PUT_IN_MAINTENANCE' | 'RETIRE';

export interface ChangeLocationStatusRequest {
  action: LocationStatusAction;
  reason: string;
}

// ---- Legal Entity ----

export interface LegalEntity {
  id: string;
  code: string;
  name: string;
  functionalCurrency: string;
  allowNegativeStock: boolean;
  active: boolean;
  version: number;
  audit: AuditInfo;
}

export interface UpsertLegalEntityRequest {
  code: string;
  name: string;
  functionalCurrency: string;
  allowNegativeStock: boolean;
}

// ---- Stock Ledger ----

export interface MovementEndpointRequest {
  system?: SystemBucket | null;
  legalEntityId?: string | null;
  siteId?: string | null;
  locationId?: string | null;
  itemId?: string | null;
  lot?: string | null;
  serial?: string | null;
  ownership?: OwnershipType | null;
  status?: BucketStatus | null;
}

export interface MovementLineRequest {
  source: MovementEndpointRequest;
  dest: MovementEndpointRequest;
  quantity: number;
  unitCost?: number | null;
  currency?: string | null;
}

export interface PostMovementsRequest {
  effectiveDate: string;
  reasonCode: string;
  documentRef?: string | null;
  lines: MovementLineRequest[];
}

export interface MovementEndpoint {
  systemBucket: SystemBucket | null;
  legalEntityId: string | null;
  siteId: string | null;
  locationId: string | null;
  itemId: string | null;
  lot: string | null;
  serial: string | null;
  ownership: OwnershipType;
  status: BucketStatus;
}

export interface Movement {
  id: string;
  movementSetId: string;
  postedAt: string;
  effectiveDate: string;
  source: MovementEndpoint;
  dest: MovementEndpoint;
  quantity: number;
  reasonCode: string;
  documentRef: string | null;
  unitCost: number | null;
  currency: string | null;
  actorId: string;
  deviceId: string | null;
  reversalOf: string | null;
}

export interface MovementSet {
  id: string;
  idempotencyKey: string;
  postedAt: string;
  actorId: string;
  reversalOfSetId: string | null;
}

export interface PostMovementsOutput {
  movementSet: MovementSet;
  movements: Movement[];
}

export interface StockBucketBalance {
  bucketKey: string;
  legalEntityId: string | null;
  siteId: string | null;
  locationId: string | null;
  itemId: string | null;
  lot: string | null;
  serial: string | null;
  ownership: OwnershipType;
  status: BucketStatus;
  quantity: number;
  updatedAt: string;
}

// ---- Goods Receipt & Putaway (RCV) ----
// No list/search endpoint exists (only POST /v1/receipts and GET /v1/receipts/{id}) -- same
// direct-id + session-log UI pattern as the Ledger module.

export interface ReceiptLine {
  itemId: string;
  expectedQuantity: number;
  receivedQuantity: number;
  lot: string | null;
  serial: string | null;
  expiryDate: string | null;
  unitCost: number | null;
  destLocationId: string | null;
  requiresInspection: boolean;
  overToleranceApproved: boolean;
  overToleranceApprover: string | null;
  damaged: boolean;
  notes: string | null;
}

export interface ReceiptDocument {
  id: string;
  reference: string;
  sourceType: ReceiptSourceType;
  sourceRef: string | null;
  legalEntityId: string;
  siteId: string;
  supplierRef: string | null;
  blindReason: string | null;
  blindApprover: string | null;
  state: ReceiptState;
  lines: ReceiptLine[];
  movementSetId: string | null;
  version: number;
  audit: AuditInfo;
}

export interface OpenReceiptRequest {
  sourceType: ReceiptSourceType;
  sourceRef: string | null;
  legalEntityId: string;
  siteId: string;
  supplierRef: string | null;
  blindReason: string | null;
  blindApprover: string | null;
}

export interface AddReceiptLineRequest {
  itemId: string;
  expectedQuantity: number;
  receivedQuantity: number;
  lot: string | null;
  serial: string | null;
  expiryDate: string | null;
  unitCost: number | null;
  requiresInspection: boolean;
  damaged: boolean;
  notes: string | null;
  overToleranceApproved: boolean;
  overToleranceApprover: string | null;
  shelfLifeOverride: boolean;
}

export interface PostReceiptRequest {
  effectiveDate: string;
}

export interface LineVariance {
  itemId: string;
  expectedQuantity: number;
  receivedQuantity: number;
  variance: number;
}

export interface CloseReceiptOutput {
  receipt: ReceiptDocument;
  variances: LineVariance[];
}

// ---- Inter-site Transfers (TRF) ----
// No list/search endpoint exists (only POST /v1/transfers and GET /v1/transfers/{id}) -- same
// direct-id + session-log UI pattern as the Ledger module.

export interface TransferOrder {
  id: string;
  sourceEntityId: string | null;
  sourceSiteId: string;
  sourceLocationId: string;
  destEntityId: string | null;
  destSiteId: string;
  destLocationId: string | null;
  itemId: string;
  quantity: number;
  lot: string | null;
  serial: string | null;
  state: TransferState;
  priceMethod: TransferPriceMethod;
  transferPrice: number | null;
  currency: string | null;
  fxRate: number | null;
  despatchedAt: string | null;
  receivedAt: string | null;
  despatchMovementSetId: string | null;
  receiptMovementSetId: string | null;
  actualReceivedQuantity: number | null;
  discrepancyNoted: boolean;
  version: number;
  audit: AuditInfo;
}

export interface CreateTransferRequest {
  sourceSiteId: string;
  sourceLocationId: string;
  destSiteId: string;
  itemId: string;
  quantity: number;
  lot: string | null;
  serial: string | null;
}

export interface DespatchTransferRequest {
  priceMethod: TransferPriceMethod;
  transferPrice: number | null;
  currency: string | null;
  fxRate: number | null;
}

export interface ReceiveTransferRequest {
  destLocationId: string;
  actualReceivedQuantity: number;
}

// ---- RFC 9457 ProblemDetail error shape (GlobalExceptionHandler) ----

export interface ProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
  [extra: string]: unknown;
}
