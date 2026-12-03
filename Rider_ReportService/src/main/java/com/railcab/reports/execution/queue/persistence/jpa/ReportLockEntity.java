package com.railcab.reports.execution.queue.persistence.jpa;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Row of {@code report_lock}. The key already carries the organization, so the table is not tenant-discriminated. */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "report_lock")
public class ReportLockEntity {

    @Id
    @Column(name = "lock_key")
    private String lockKey;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant expiresAt;
}
