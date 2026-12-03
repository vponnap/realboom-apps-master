package com.railcab.reports.setup.audit.service;

import com.railcab.reports.archival.service.ArchivalLookupService;
import com.railcab.reports.exceptions.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.setup.audit.model.AuditLogEntry;
import com.railcab.reports.setup.audit.repository.AuditLogEntryRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class AuditLogServiceImpl implements AuditLogService {

    private final AuditLogEntryRepository auditLogEntryRepository;
    private final ArchivalLookupService archivalLookupService;

    @Override
    @Transactional
    public void log(AuditLogEntry entry) {
        if (entry == null) {
            return;
        }
        try {
            auditLogEntryRepository.save(entry);
        } catch (Exception ex) {
            log.warn(ReportsConstants.LOG_AUDIT_PERSIST_FAILED, ex);
        }
    }

    @Override
    public AuditLogEntry getAuditlogById(String id) {
        if (!StringUtils.hasText(id)) {
            throw new IllegalArgumentException(ReportsConstants.ERR_AUDIT_LOG_ID_EMPTY);
        }
        AuditLogEntry auditLog = auditLogEntryRepository.findById(id).orElse(null);
        if (auditLog == null) {
            auditLog = archivalLookupService.findByIdWithFallback(
                    ReportsConstants.COLLECTION_AUDIT_LOG,
                    id,
                    AuditLogEntry.class);
        }
        if (auditLog == null) {
            throw new ResourceNotFoundException(ReportsConstants.ERR_AUDIT_LOG_NOT_FOUND_FOR_ID + id);
        }
        return auditLog;
    }
}
