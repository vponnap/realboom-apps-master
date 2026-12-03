package com.railcab.wallet.domain.model;

/** The manual money movements that can need a second person's approval. */
public enum ApprovalAction {
    GRANT, FLOAT_TOPUP, ADJUSTMENT
}
