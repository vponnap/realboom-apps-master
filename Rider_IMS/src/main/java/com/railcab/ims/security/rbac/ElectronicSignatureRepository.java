package com.railcab.ims.security.rbac;

/** Append-only port — no update/delete method, matching CFR-02/03's tamper-evidence requirement. */
public interface ElectronicSignatureRepository {
    ElectronicSignature append(ElectronicSignature signature);
}
