package com.railcab.ims.security.rbac;

import java.time.Instant;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * §12.3 CFR-02/03: "Electronic signatures capture the signer's printed name, date and time, and
 * the meaning of the signature" and "are linked to their records so they cannot be excised,
 * copied, or transferred." The link is a SHA-256 hash over (actorId, printedName, actionMeaning,
 * subjectType, subjectId, signedAt) — a simplified stand-in for a full PKI-backed signature, but
 * still tamper-evident: any change to the signed fields changes the hash.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ElectronicSignature {
    private String id;
    private String actorId;
    private String printedName;
    private String actionMeaning;
    private String subjectType;
    private String subjectId;
    private Instant signedAt;
    private String recordHash;
}
