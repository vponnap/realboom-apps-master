package com.matrimonial.api.service.storage;

/**
 * Why a file is being uploaded to Rider_DMS. An organization can map each purpose to a DMS document type code with
 * {@code app.dms.document-types.<PURPOSE>}; a purpose with no mapping is uploaded exactly as before (category rule only).
 */
public enum DmsUploadPurpose {

    /** A member's profile photo ({@code ProfilePhotoService}). */
    PROFILE_PHOTO,

    /** A photo or document attached to a chat message ({@code MessageAttachmentService}). */
    MESSAGE_ATTACHMENT,

    /** A file saved before the DMS move, copied over once at startup ({@code LegacyMediaMigrator}). */
    LEGACY_MIGRATION
}
