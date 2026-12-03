package com.railcab.ims.scanning;

import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;

import com.railcab.ims.audit.AuditRecorder;
import com.railcab.ims.common.BusinessRuleViolationException;
import com.railcab.ims.common.NotFoundException;

/** §5.11 Barcode, RFID & mobile (SCN) — see {@code Gs1Parser}/{@code ScanEvent} class comments for scope. */
@Service
public class ScanningService implements ScanningServiceUseCase {

    private final DeviceRepository deviceRepository;
    private final ScanEventRepository scanEventRepository;
    private final AuditRecorder auditRecorder;

    public ScanningService(DeviceRepository deviceRepository, ScanEventRepository scanEventRepository,
            AuditRecorder auditRecorder) {
        this.deviceRepository = deviceRepository;
        this.scanEventRepository = scanEventRepository;
        this.auditRecorder = auditRecorder;
    }

    @Override
    public DeviceOutput registerDevice(RegisterDeviceInput input) {
        Device device = Device.builder()
                .id(input.deviceId())
                .deviceType(input.deviceType())
                .assignedToUserId(input.assignedToUserId())
                .firmwareVersion(input.firmwareVersion())
                .lastSeenAt(Instant.now())
                .active(true)
                .build();
        Device saved = deviceRepository.save(device);
        auditRecorder.record("Device", saved.getId(), "REGISTER", input.actorId(), null, saved.getDeviceType().name(), null);
        return new DeviceOutput(saved);
    }

    @Override
    public DeviceOutput heartbeat(HeartbeatInput input) {
        Device device = find(input.deviceId());
        Device updated = device.toBuilder()
                .batteryPercent(input.batteryPercent())
                .firmwareVersion(input.firmwareVersion() != null ? input.firmwareVersion() : device.getFirmwareVersion())
                .lastSeenAt(Instant.now())
                .version(device.getVersion() + 1)
                .build();
        return new DeviceOutput(deviceRepository.save(updated));
    }

    @Override
    public DeviceOutput deactivateDevice(DeactivateDeviceInput input) {
        Device device = find(input.deviceId());
        Device updated = device.toBuilder()
                .active(false)
                .deactivationReason(input.reason())
                .version(device.getVersion() + 1)
                .build();
        Device saved = deviceRepository.save(updated);
        auditRecorder.record("Device", saved.getId(), "DEACTIVATE", input.actorId(), "active", "inactive", input.reason());
        return new DeviceOutput(saved);
    }

    @Override
    public DeviceOutput getDevice(GetDeviceInput input) {
        return new DeviceOutput(find(input.deviceId()));
    }

    @Override
    public ScanResult submitScan(SubmitScanInput input) {
        var existing = scanEventRepository.findById(input.eventId());
        if (existing.isPresent()) {
            // FR-SCN-004: replaying the same client event id produces exactly one result.
            return new ScanResult(input.eventId(), true, parse(existing.get().getRawData()));
        }
        List<Gs1Element> elements = parse(input.rawData());
        scanEventRepository.save(ScanEvent.builder()
                .id(input.eventId())
                .deviceId(input.deviceId())
                .rawData(input.rawData())
                .clientCapturedAt(input.clientCapturedAt())
                .receivedAt(Instant.now())
                .build());
        return new ScanResult(input.eventId(), false, elements);
    }

    private List<Gs1Element> parse(String rawData) {
        try {
            return Gs1Parser.parse(rawData);
        } catch (BusinessRuleViolationException gs1NotRecognised) {
            // Not a GS1-AI payload — try the flat-GTIN symbologies (EAN-13/UPC-A/ITF-14) before giving up.
            String gtin = Gs1Parser.parseFlatGtin(rawData);
            return List.of(new Gs1Element("01", gtin));
        }
    }

    @Override
    public SubmitScanBatchOutput submitScanBatch(SubmitScanBatchInput input) {
        // FR-SCN-003: replayed strictly in the order supplied (the caller's own capture order).
        List<ScanResult> results = input.scans().stream().map(this::submitScan).toList();
        return new SubmitScanBatchOutput(results);
    }

    private Device find(String id) {
        return deviceRepository.findById(id).orElseThrow(() -> new NotFoundException("Device " + id + " not found"));
    }
}
