package com.railcab.ims.scanning;

import java.time.Instant;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.ims.enums.ImsEnums.DeviceType;
import com.railcab.ims.security.ActorContext;

/** §5.11 Barcode, RFID & mobile (SCN). */
@RestController
public class ScanningController {

    private final ScanningServiceUseCase service;
    private final ActorContext actorContext;

    public ScanningController(ScanningServiceUseCase service, ActorContext actorContext) {
        this.service = service;
        this.actorContext = actorContext;
    }

    public record RegisterDeviceRequest(String deviceId, DeviceType deviceType, String assignedToUserId,
            String firmwareVersion) {}
    public record HeartbeatRequest(Integer batteryPercent, String firmwareVersion) {}
    public record DeactivateDeviceRequest(String reason) {}
    public record ScanRequest(String eventId, String deviceId, String rawData, Instant clientCapturedAt) {}
    public record ScanBatchRequest(List<ScanRequest> scans) {}

    @PostMapping("/v1/scanning/devices")
    public Device registerDevice(@RequestBody RegisterDeviceRequest r) {
        return service.registerDevice(new ScanningServiceUseCase.RegisterDeviceInput(r.deviceId(), r.deviceType(),
                r.assignedToUserId(), r.firmwareVersion(), actorContext.currentActorId())).device();
    }

    @GetMapping("/v1/scanning/devices/{id}")
    public Device getDevice(@PathVariable String id) {
        return service.getDevice(new ScanningServiceUseCase.GetDeviceInput(id)).device();
    }

    @PostMapping("/v1/scanning/devices/{id}/heartbeat")
    public Device heartbeat(@PathVariable String id, @RequestBody HeartbeatRequest r) {
        return service.heartbeat(new ScanningServiceUseCase.HeartbeatInput(id, r.batteryPercent(), r.firmwareVersion(),
                actorContext.currentActorId())).device();
    }

    @PostMapping("/v1/scanning/devices/{id}/deactivate")
    public Device deactivate(@PathVariable String id, @RequestBody DeactivateDeviceRequest r) {
        return service.deactivateDevice(new ScanningServiceUseCase.DeactivateDeviceInput(id, r.reason(),
                actorContext.currentActorId())).device();
    }

    @PostMapping("/v1/scanning/scans")
    public ScanningServiceUseCase.ScanResult submitScan(@RequestBody ScanRequest r) {
        return service.submitScan(new ScanningServiceUseCase.SubmitScanInput(r.eventId(), r.deviceId(), r.rawData(),
                r.clientCapturedAt()));
    }

    @PostMapping("/v1/scanning/scans/batch")
    public ScanningServiceUseCase.SubmitScanBatchOutput submitScanBatch(@RequestBody ScanBatchRequest r) {
        List<ScanningServiceUseCase.SubmitScanInput> inputs = r.scans().stream()
                .map(s -> new ScanningServiceUseCase.SubmitScanInput(s.eventId(), s.deviceId(), s.rawData(), s.clientCapturedAt()))
                .toList();
        return service.submitScanBatch(new ScanningServiceUseCase.SubmitScanBatchInput(inputs));
    }
}
