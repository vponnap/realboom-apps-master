package com.railcab.ims.scanning;

import java.time.Instant;
import java.util.List;

import com.railcab.ims.enums.ImsEnums.DeviceType;

public interface ScanningServiceUseCase {

    record RegisterDeviceInput(String deviceId, DeviceType deviceType, String assignedToUserId,
                                String firmwareVersion, String actorId) {}
    record DeviceOutput(Device device) {}
    DeviceOutput registerDevice(RegisterDeviceInput input);

    record HeartbeatInput(String deviceId, Integer batteryPercent, String firmwareVersion, String actorId) {}
    DeviceOutput heartbeat(HeartbeatInput input);

    record DeactivateDeviceInput(String deviceId, String reason, String actorId) {}
    DeviceOutput deactivateDevice(DeactivateDeviceInput input);

    record GetDeviceInput(String deviceId) {}
    DeviceOutput getDevice(GetDeviceInput input);

    /** A single decoded scan, GS1 application-identifier-parsed. */
    record ScanResult(String eventId, boolean replay, List<Gs1Element> elements) {}

    record SubmitScanInput(String eventId, String deviceId, String rawData, Instant clientCapturedAt) {}
    ScanResult submitScan(SubmitScanInput input);

    /** FR-SCN-003: a batch of offline-queued scans, replayed in original order, each independently idempotent. */
    record SubmitScanBatchInput(List<SubmitScanInput> scans) {}
    record SubmitScanBatchOutput(List<ScanResult> results) {}
    SubmitScanBatchOutput submitScanBatch(SubmitScanBatchInput input);
}
