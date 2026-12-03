// Mirrors com.railcab.ims.enums.ImsEnums (backend source of truth). Phase 1 scope only lists the
// enums actually consumed by Items/Locations/Ledger/LegalEntity screens.

export type ItemType = 'STOCKED' | 'NON_STOCKED' | 'KIT' | 'PHANTOM' | 'SERVICE' | 'CATCH_WEIGHT';

export type ItemStatus = 'DRAFT' | 'PENDING_APPROVAL' | 'ACTIVE' | 'RESTRICTED' | 'DISCONTINUED' | 'OBSOLETE';

export type TrackingMode = 'NONE' | 'LOT' | 'SERIAL' | 'LOT_AND_SERIAL';

export type TemperatureBand = 'AMBIENT' | 'CHILLED' | 'FROZEN' | 'CONTROLLED';

export type HazmatClass = 'NONE' | 'FLAMMABLE' | 'CORROSIVE' | 'OXIDIZER' | 'TOXIC' | 'EXPLOSIVE';

export type LocationLevel = 'SITE' | 'BUILDING' | 'ZONE' | 'AISLE' | 'RACK' | 'LEVEL' | 'BIN';

export type LocationType = 'STORAGE' | 'PICK_FACE' | 'RECEIVING' | 'STAGING' | 'SHIPPING' | 'QUARANTINE' | 'SCRAP' | 'TRANSIT' | 'PRODUCTION';

export type MixingRule = 'ANY' | 'SINGLE_ITEM' | 'SINGLE_LOT' | 'SINGLE_ITEM_AND_LOT';

export type LocationStatus = 'ACTIVE' | 'BLOCKED' | 'MAINTENANCE' | 'RETIRED';

export type BucketStatus = 'UNRESTRICTED' | 'QUARANTINE' | 'QA_HOLD' | 'DAMAGED' | 'EXPIRED' | 'ALLOCATED' | 'IN_TRANSIT' | 'CONSIGNED_IN' | 'SCRAPPED';

export type OwnershipType = 'OWNED' | 'CONSIGNED_IN' | 'CONSIGNED_OUT' | 'CUSTOMER';

export type SystemBucket = 'SUPPLIER' | 'ADJUSTMENT' | 'SCRAP' | 'CUSTOMER';

export type ReceiptSourceType = 'PO' | 'ASN' | 'TRANSFER' | 'RETURN' | 'BLIND';

export type ReceiptState = 'ARRIVED' | 'IN_PROGRESS' | 'PENDING_QA' | 'POSTED' | 'PUTAWAY_PENDING' | 'CLOSED' | 'REVERSED' | 'CANCELLED' | 'REFUSED' | 'REJECTED';

export type TransferState = 'DRAFT' | 'RELEASED' | 'IN_TRANSIT' | 'RECEIVED' | 'CLOSED' | 'CANCELLED' | 'RECALLED';

export type TransferPriceMethod = 'NOT_APPLICABLE' | 'COST' | 'COST_PLUS' | 'PRICE_LIST';

export const ITEM_TYPES: ItemType[] = ['STOCKED', 'NON_STOCKED', 'KIT', 'PHANTOM', 'SERVICE', 'CATCH_WEIGHT'];
export const TRACKING_MODES: TrackingMode[] = ['NONE', 'LOT', 'SERIAL', 'LOT_AND_SERIAL'];
export const TEMPERATURE_BANDS: TemperatureBand[] = ['AMBIENT', 'CHILLED', 'FROZEN', 'CONTROLLED'];
export const HAZMAT_CLASSES: HazmatClass[] = ['NONE', 'FLAMMABLE', 'CORROSIVE', 'OXIDIZER', 'TOXIC', 'EXPLOSIVE'];
export const LOCATION_LEVELS: LocationLevel[] = ['SITE', 'BUILDING', 'ZONE', 'AISLE', 'RACK', 'LEVEL', 'BIN'];
export const LOCATION_TYPES: LocationType[] = ['STORAGE', 'PICK_FACE', 'RECEIVING', 'STAGING', 'SHIPPING', 'QUARANTINE', 'SCRAP', 'TRANSIT', 'PRODUCTION'];
export const MIXING_RULES: MixingRule[] = ['ANY', 'SINGLE_ITEM', 'SINGLE_LOT', 'SINGLE_ITEM_AND_LOT'];
export const SYSTEM_BUCKETS: SystemBucket[] = ['SUPPLIER', 'ADJUSTMENT', 'SCRAP', 'CUSTOMER'];
export const OWNERSHIP_TYPES: OwnershipType[] = ['OWNED', 'CONSIGNED_IN', 'CONSIGNED_OUT', 'CUSTOMER'];
export const BUCKET_STATUSES: BucketStatus[] = ['UNRESTRICTED', 'QUARANTINE', 'QA_HOLD', 'DAMAGED', 'EXPIRED', 'ALLOCATED', 'IN_TRANSIT', 'CONSIGNED_IN', 'SCRAPPED'];
export const RECEIPT_SOURCE_TYPES: ReceiptSourceType[] = ['PO', 'ASN', 'TRANSFER', 'RETURN', 'BLIND'];
export const TRANSFER_PRICE_METHODS: TransferPriceMethod[] = ['NOT_APPLICABLE', 'COST', 'COST_PLUS', 'PRICE_LIST'];
