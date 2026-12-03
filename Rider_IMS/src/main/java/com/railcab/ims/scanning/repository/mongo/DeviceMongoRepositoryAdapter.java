package com.railcab.ims.scanning.repository.mongo;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.scanning.Device;
import com.railcab.ims.scanning.DeviceRepository;
import com.railcab.ims.scanning.persistence.mongo.DeviceDocument;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class DeviceMongoRepositoryAdapter implements DeviceRepository {

    private final DeviceMongoSpringRepository springRepository;

    DeviceMongoRepositoryAdapter(DeviceMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public Device save(Device device) {
        return toDomain(springRepository.save(toDocument(device)));
    }

    @Override
    public Optional<Device> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    private Device toDomain(DeviceDocument doc) {
        return Device.builder()
                .id(doc.getId())
                .deviceType(doc.getDeviceType())
                .assignedToUserId(doc.getAssignedToUserId())
                .firmwareVersion(doc.getFirmwareVersion())
                .batteryPercent(doc.getBatteryPercent())
                .lastSeenAt(doc.getLastSeenAt())
                .active(doc.isActive())
                .deactivationReason(doc.getDeactivationReason())
                .version(doc.getVersion())
                .build();
    }

    private DeviceDocument toDocument(Device device) {
        return DeviceDocument.builder()
                .id(device.getId())
                .deviceType(device.getDeviceType())
                .assignedToUserId(device.getAssignedToUserId())
                .firmwareVersion(device.getFirmwareVersion())
                .batteryPercent(device.getBatteryPercent())
                .lastSeenAt(device.getLastSeenAt())
                .active(device.isActive())
                .deactivationReason(device.getDeactivationReason())
                .version(device.getVersion())
                .build();
    }
}
