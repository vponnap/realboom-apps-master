package com.railcab.wallet.application.view;

/** Where a request for approval went: the change request that tracks it (reviewed under Change Requests). */
public record ApprovalSubmitted(String changeRequestId, String status) {
}
