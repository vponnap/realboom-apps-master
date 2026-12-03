package com.railcab.ims.scanning.repository.jpa;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.scanning.Device;
import com.railcab.ims.scanning.DeviceRepository;
import com.railcab.ims.scanning.persistence.jpa.DeviceEntity;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class DeviceJpaRepositoryAdapter implements DeviceRepository {

    private final DeviceJpaSpringRepository springRepository;

    DeviceJpaRepositoryAdapter(DeviceJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public Device save(Device device) {
        return toDomain(springRepository.save(toEntity(device)));
    }

    @Override
    public Optional<Device> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    private Device toDomain(DeviceEntity entity) {
        return Device.builder()
                .id(entity.getId())
                .deviceType(entity.getDeviceType())
                .assignedToUserId(entity.getAssignedToUserId())
                .firmwareVersion(entity.getFirmwareVersion())
                .batteryPercent(entity.getBatteryPercent())
                .lastSeenAt(entity.getLastSeenAt())
                .active(entity.isActive())
                .deactivationReason(entity.getDeactivationReason())
                .version(entity.getVersion())
                .build();
    }

    private DeviceEntity toEntity(Device device) {
        return DeviceEntity.builder()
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
