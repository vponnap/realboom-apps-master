package com.railcab.ims.enums;

/**
 * Namespace for every enumerated domain value in IMS, grouped here the same way UAM groups its
 * enums in {@code UamEnums} — one file, easy to scan, no one-class-per-enum sprawl across
 * feature packages.
 */
public final class ImsEnums {

    private ImsEnums() {
    }

    /** Item & SKU master data (§5.1). */
    public enum ItemType {
        STOCKED, NON_STOCKED, KIT, PHANTOM, SERVICE, CATCH_WEIGHT
    }

    /** Item lifecycle state machine (§6.1). */
    public enum ItemStatus {
        DRAFT, PENDING_APPROVAL, ACTIVE, RESTRICTED, DISCONTINUED, OBSOLETE
    }

    /** §4.2 tracking_mode — immutable once stock exists for the item (FR-ITM-005). */
    public enum TrackingMode {
        NONE, LOT, SERIAL, LOT_AND_SERIAL
    }

    /** §4.2/§4.3 temperature_band — enforced between item and location (BR-030). */
    public enum TemperatureBand {
        AMBIENT, CHILLED, FROZEN, CONTROLLED
    }

    /** §4.2 hazmat_class — drives storage segregation (BR-033) and carrier eligibility. */
    public enum HazmatClass {
        NONE, FLAMMABLE, CORROSIVE, OXIDIZER, TOXIC, EXPLOSIVE
    }

    /** §4.3 location hierarchy level, site to bin, depth capped at 6 (FR-LOC-001). */
    public enum LocationLevel {
        SITE, BUILDING, ZONE, AISLE, RACK, LEVEL, BIN
    }

    /** §4.3 location_type. */
    public enum LocationType {
        STORAGE, PICK_FACE, RECEIVING, STAGING, SHIPPING, QUARANTINE, SCRAP, TRANSIT, PRODUCTION
    }

    /** §4.3 mixing_rule (BR-032). */
    public enum MixingRule {
        ANY, SINGLE_ITEM, SINGLE_LOT, SINGLE_ITEM_AND_LOT
    }

    /** §4.3 location status — BLOCKED excludes from ATP but keeps stock on the balance sheet (FR-LOC-008). */
    public enum LocationStatus {
        ACTIVE, BLOCKED, MAINTENANCE, RETIRED
    }

    /** §6.3 stock (bucket) status. */
    public enum BucketStatus {
        UNRESTRICTED, QUARANTINE, QA_HOLD, DAMAGED, EXPIRED, ALLOCATED, IN_TRANSIT, CONSIGNED_IN, SCRAPPED
    }

    /** §2.4 ownership dimension of a stock bucket. */
    public enum OwnershipType {
        OWNED, CONSIGNED_IN, CONSIGNED_OUT, CUSTOMER
    }

    /** §2.3 system buckets — counterparties that make every movement balance without needing their own on-hand row. */
    public enum SystemBucket {
        SUPPLIER, ADJUSTMENT, SCRAP, CUSTOMER
    }

    /** §4.5 Lot.quality_status. */
    public enum LotQualityStatus {
        UNRESTRICTED, QUARANTINE, HOLD, REJECTED, RELEASED
    }

    /** §6.4 serial unit state machine. */
    public enum SerialUnitState {
        IN_STOCK, ALLOCATED, IN_TRANSIT, SHIPPED, RETURNED, SCRAPPED
    }

    /** Recall lifecycle (§5.4 FR-TRC-006). */
    public enum RecallStatus {
        OPEN, CLOSED
    }

    /** §5.10 FR-VAL-001 costing methods. */
    public enum CostMethod {
        FIFO, LIFO, WEIGHTED_AVERAGE, STANDARD, SPECIFIC_IDENTIFICATION
    }

    /** §7.5 BR-050/BR-005 accounting period lifecycle. */
    public enum PeriodStatus {
        OPEN, SOFT_CLOSED, HARD_CLOSED
    }

    /** §5.3 FR-RCV-001 receipt source. */
    public enum ReceiptSourceType {
        PO, ASN, TRANSFER, RETURN, BLIND
    }

    /** §6.2 receipt document state machine. */
    public enum ReceiptState {
        ARRIVED, IN_PROGRESS, PENDING_QA, POSTED, PUTAWAY_PENDING, CLOSED, REVERSED, CANCELLED, REFUSED, REJECTED
    }

    /** §6.6 count document state machine. */
    public enum CountState {
        PLANNED, ASSIGNED, COUNTING, COUNTED, RECOUNT, PENDING_APPROVAL, APPROVED, REJECTED, MATCHED, POSTED
    }

    /** §5.6 transfer order state machine. */
    public enum TransferState {
        DRAFT, RELEASED, IN_TRANSIT, RECEIVED, CLOSED, CANCELLED, RECALLED
    }

    /** §5.6 FR-TRF-003 intercompany transfer pricing. */
    public enum TransferPriceMethod {
        NOT_APPLICABLE, COST, COST_PLUS, PRICE_LIST
    }

    /** §6.5 outbound order state machine. */
    public enum OutboundOrderState {
        NEW, RESERVED, ALLOCATED, BACKORDER, CANCELLED, RELEASED, PICKING, PICKED, SHORT, PACKED, MANIFESTED,
        SHIPPED, CLOSED, RETURNED
    }

    /** §5.5 FR-OUT-001 demand source. */
    public enum DemandChannel {
        ERP_SALES_ORDER, ECOMMERCE, MARKETPLACE, TRANSFER_ORDER, WORK_ORDER
    }

    /** §5.9 return/RMA state machine. */
    public enum ReturnState {
        REQUESTED, AUTHORISED, RECEIVED, GRADED, DISPOSITIONED, CLOSED, REJECTED, CANCELLED
    }

    /** §5.9 FR-RTN-004 condition grade. */
    public enum ReturnGrade {
        A_AS_NEW, B_COSMETIC_DEFECT, C_DAMAGED, D_UNSALVAGEABLE
    }

    /** §5.9 FR-RTN-005 disposition outcomes. */
    public enum ReturnDisposition {
        RESTOCK_AS_NEW, RESTOCK_GRADED, REFURBISH, REPAIR, RETURN_TO_VENDOR, QUARANTINE, SCRAP
    }

    /** §5.8 FR-RPL-001 replenishment policy type. */
    public enum ReplenishmentPolicyType {
        MIN_MAX, REORDER_POINT, EOQ, PERIOD_ORDER_QUANTITY
    }

    /** §5.8 FR-RPL-007 proposal disposition. */
    public enum ProposalStatus {
        PROPOSED, ACCEPTED, AMENDED, DEFERRED, REJECTED, RELEASED
    }

    /** §5.8 proposal fulfilment type. */
    public enum ProposalType {
        PURCHASE, TRANSFER
    }

    /** §5.11 FR-SCN-008 device class. */
    public enum DeviceType {
        HANDHELD_SCANNER, HANDHELD_VOICE, TABLET, RFID_PORTAL, DESKTOP
    }

    /** §5.13 FR-INT-004/005 inbound integration channel. */
    public enum IntegrationChannel {
        EDI, FLAT_FILE
    }

    /** §5.13 inbound message processing status. */
    public enum IntegrationMessageStatus {
        RECEIVED, PROCESSED, FAILED
    }
}
