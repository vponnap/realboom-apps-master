package com.railcab.ims.traceability;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.BusinessRuleViolationException;
import com.railcab.ims.enums.ImsEnums.SerialUnitState;
import com.railcab.ims.ledger.TrackingPort;

@Component
public class TrackingPortAdapter implements TrackingPort {

    private final LotRepository lotRepository;
    private final SerialUnitRepository serialUnitRepository;

    public TrackingPortAdapter(LotRepository lotRepository, SerialUnitRepository serialUnitRepository) {
        this.lotRepository = lotRepository;
        this.serialUnitRepository = serialUnitRepository;
    }

    @Override
    public CheckResult checkAllowed(String itemId, String lot, String serial) {
        if (StringUtils.hasText(lot)) {
            Optional<Lot> existing = lotRepository.findById(Lot.idOf(itemId, lot));
            if (existing.isPresent() && existing.get().isBlockedForMovement()) {
                return CheckResult.blocked("Lot " + lot + " is on hold or recall (BR-043)");
            }
        }
        if (StringUtils.hasText(serial)) {
            Optional<SerialUnit> existing = serialUnitRepository.findBySerialNumber(serial);
            if (existing.isPresent() && existing.get().getState() == SerialUnitState.SCRAPPED) {
                return CheckResult.blocked("Serial " + serial + " was scrapped and can never be reused (BR-006)");
            }
        }
        return CheckResult.permit();
    }

    @Override
    public void onReceipt(String itemId, String lot, String serial, String destBucketKey, String actorId) {
        Instant now = Instant.now();
        if (StringUtils.hasText(lot)) {
            String lotId = Lot.idOf(itemId, lot);
            if (lotRepository.findById(lotId).isEmpty()) {
                lotRepository.save(Lot.builder()
                        .id(lotId).itemId(itemId).lotNumber(lot)
                        .audit(AuditInfo.createdBy(actorId, now))
                        .build());
            }
        }
        if (StringUtils.hasText(serial)) {
            Optional<SerialUnit> existing = serialUnitRepository.findBySerialNumber(serial);
            if (existing.isPresent()) {
                throw new BusinessRuleViolationException("BR-006",
                        "Serial " + serial + " already exists (state " + existing.get().getState() + ") and cannot be received again");
            }
            serialUnitRepository.save(SerialUnit.builder()
                    .serialNumber(serial).itemId(itemId)
                    .lotId(StringUtils.hasText(lot) ? Lot.idOf(itemId, lot) : null)
                    .state(SerialUnitState.IN_STOCK).currentBucketKey(destBucketKey)
                    .audit(AuditInfo.createdBy(actorId, now))
                    .build());
        }
    }

    @Override
    public void onScrap(String itemId, String lot, String serial, String actorId) {
        if (!StringUtils.hasText(serial)) {
            return;
        }
        SerialUnit existing = serialUnitRepository.findBySerialNumber(serial)
                .orElseThrow(() -> new BusinessRuleViolationException("BR-006", "Serial " + serial + " is not a known tracked unit"));
        SerialUnitState next = SerialUnit.nextState(existing.getState(), SerialUnit.Trigger.SCRAP);
        if (next == null) {
            throw new BusinessRuleViolationException("BR-006", "Serial " + serial + " is already scrapped");
        }
        serialUnitRepository.save(existing.toBuilder()
                .state(next).currentBucketKey(null)
                .version(existing.getVersion() + 1)
                .audit(existing.getAudit().touchedBy(actorId, Instant.now()))
                .build());
    }

    @Override
    public void onRelocate(String itemId, String lot, String serial, String destBucketKey) {
        if (!StringUtils.hasText(serial)) {
            return;
        }
        serialUnitRepository.findBySerialNumber(serial)
                .ifPresent(existing -> serialUnitRepository.save(existing.toBuilder()
                        .currentBucketKey(destBucketKey)
                        .version(existing.getVersion() + 1)
                        .build()));
    }
}
