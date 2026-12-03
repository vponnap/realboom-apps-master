package com.railcab.reports.setup.systemconfig.repository.jpa;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.systemconfig.persistence.jpa.SystemConfigurationEntity;
import com.railcab.reports.setup.systemconfig.repository.SystemConfigurationRepository;

@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "jpa")
public class SystemConfigurationJpaRepositoryAdapter implements SystemConfigurationRepository {

    private final SystemConfigurationJpaSpringRepository springRepository;

    public SystemConfigurationJpaRepositoryAdapter(SystemConfigurationJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public SystemConfiguration save(SystemConfiguration config) {
        return toDomain(springRepository.save(toEntity(config)));
    }

    @Override
    public SystemConfiguration update(SystemConfiguration config) {
        return toDomain(springRepository.save(toEntity(config)));
    }

    @Override
    public Optional<SystemConfiguration> findByProductName(String productName) {
        return springRepository.findByProductName(productName).map(this::toDomain);
    }

    @Override
    public Optional<SystemConfiguration> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    @Override
    public Optional<SystemConfiguration> findByIdNotDeleted(String id) {
        return springRepository.findByIdAndIsDeleted(id, false).map(this::toDomain);
    }

    @Override
    public Optional<SystemConfiguration> findByProductNameNotDeleted(String productName) {
        return springRepository.findByProductNameAndIsDeleted(productName, false).map(this::toDomain);
    }

    @Override
    public List<SystemConfiguration> findAllNotDeleted() {
        return springRepository.findByIsDeleted(false).stream().map(this::toDomain).toList();
    }

    @Override
    public List<SystemConfiguration> findAllByProductNameNotDeleted(String productName) {
        return springRepository.findByProductNameAndIsDeletedNot(productName, true).stream().map(this::toDomain).toList();
    }

    @Override
    public Optional<SystemConfiguration> findByMerchantConfigEndpointActiveNotDeleted(String endpoint) {
        return springRepository.findByMerchantConfigEndpointAndIsDeletedAndActive(endpoint, false, true)
                .map(this::toDomain);
    }

    @Override
    public List<SystemConfiguration> findAll() {
        return springRepository.findAll().stream().map(this::toDomain).toList();
    }

    private SystemConfiguration toDomain(SystemConfigurationEntity entity) {
        SystemConfiguration config = entity.getPayload();
        config.setId(entity.getId());
        return config;
    }

    private SystemConfigurationEntity toEntity(SystemConfiguration config) {
        return SystemConfigurationEntity.builder()
                .id(config.getId())
                .productName(config.getProductName())
                .isDeleted(config.getIsDeleted())
                .active(config.getActive())
                .merchantConfigEndpoint(config.getMerchantConfigEndpoint())
                .payload(config)
                .build();
    }
}
