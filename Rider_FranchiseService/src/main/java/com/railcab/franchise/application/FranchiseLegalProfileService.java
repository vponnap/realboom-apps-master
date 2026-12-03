package com.railcab.franchise.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.audit.AuditRecorder;
import com.railcab.franchise.domain.legal.LegalProfile;
import com.railcab.franchise.domain.legal.LegalProfileConstants;
import com.railcab.franchise.domain.legal.LegalProfileDraft;
import com.railcab.franchise.domain.legal.LegalProfileRules;
import com.railcab.franchise.domain.legal.LegalProfileStore;

/**
 * Keeps franchises' legal profiles. A save replaces the whole profile under optimistic locking (the version the caller read must
 * still be the stored one) and is audited with its before and after once it has been committed.
 */
@Service
public class FranchiseLegalProfileService implements FranchiseLegalProfileUseCase {

    private final FranchiseStore franchises;
    private final LegalProfileStore profiles;
    private final AuditRecorder audit;
    private final TransactionTemplate transaction;
    private final Clock clock;

    public FranchiseLegalProfileService(FranchiseStore franchises, LegalProfileStore profiles, AuditRecorder audit,
                                        TransactionTemplate transaction, Clock clock) {
        this.franchises = franchises;
        this.profiles = profiles;
        this.audit = audit;
        this.transaction = transaction;
        this.clock = clock;
    }

    @Override
    public LegalProfile get(String tenantId, String franchiseId) {
        FranchiseView franchise = requireFranchise(tenantId, franchiseId);
        return read(tenantId, franchise.unitId());
    }

    @Override
    public LegalProfile update(String tenantId, String actorUserId, String franchiseId, LegalProfileDraft draft) {
        FranchiseView franchise = requireFranchise(tenantId, franchiseId);
        LegalProfile wanted = LegalProfileRules.normalise(draft);
        return save(tenantId, actorUserId, franchise.unitId(), wanted, draft == null ? null : draft.version());
    }

    @Override
    public LegalProfile getMine(String tenantId, String callerUserId, String franchiseId) {
        FranchiseView franchise = requireOwned(tenantId, callerUserId, franchiseId);
        return read(tenantId, franchise.unitId());
    }

    @Override
    public LegalProfile updateMine(String tenantId, String callerUserId, String franchiseId, LegalProfileDraft draft) {
        FranchiseView franchise = requireOwned(tenantId, callerUserId, franchiseId);
        LegalProfile wanted = LegalProfileRules.normalise(draft);
        return save(tenantId, callerUserId, franchise.unitId(), wanted, draft == null ? null : draft.version());
    }

    private LegalProfile read(String tenantId, String franchiseId) {
        return profiles.find(tenantId, franchiseId).orElseGet(LegalProfile::empty);
    }

    private LegalProfile save(String tenantId, String actorUserId, String franchiseId, LegalProfile wanted, Long expectedVersion) {
        Instant now = clock.instant();
        LegalProfile[] before = new LegalProfile[1];
        LegalProfile saved = transaction.execute(tx -> {
            Optional<LegalProfile> current = profiles.find(tenantId, franchiseId);
            before[0] = current.orElse(null);
            boolean written = expectedVersion == null
                    ? current.isEmpty() && profiles.insert(tenantId, franchiseId, wanted, actorUserId, now)
                    : current.isPresent() && expectedVersion.equals(current.get().version())
                            && profiles.update(tenantId, franchiseId, wanted, expectedVersion, actorUserId, now);
            if (!written) {
                throw FranchiseException.conflict(LegalProfileConstants.STALE_VERSION);
            }
            return read(tenantId, franchiseId);
        });
        audit.record(new AuditRecorder.Change(tenantId, actorUserId,
                before[0] == null ? LegalProfileConstants.AUDIT_CREATED : LegalProfileConstants.AUDIT_UPDATED,
                LegalProfileConstants.AUDIT_SUBJECT, franchiseId, before[0], saved));
        return saved;
    }

    /** Any franchise of the organization, whatever its status; one that does not exist (or is another organization's) is a 404. */
    private FranchiseView requireFranchise(String tenantId, String franchiseId) {
        if (franchiseId == null || franchiseId.isBlank()) {
            throw FranchiseException.notFound(LegalProfileConstants.FRANCHISE_NOT_FOUND + franchiseId);
        }
        return franchises.findAnyStatus(tenantId, franchiseId.trim())
                .orElseThrow(() -> FranchiseException.notFound(LegalProfileConstants.FRANCHISE_NOT_FOUND + franchiseId));
    }

    /** The franchise, only when the caller owns it; a missing one and someone else's are answered alike. */
    private FranchiseView requireOwned(String tenantId, String callerUserId, String franchiseId) {
        FranchiseView franchise = requireFranchise(tenantId, franchiseId);
        if (callerUserId == null || !callerUserId.equals(franchise.ownerUserId())) {
            throw FranchiseException.notFound(LegalProfileConstants.FRANCHISE_NOT_FOUND + franchiseId);
        }
        return franchise;
    }
}
