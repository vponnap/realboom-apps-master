package com.railcab.reports.execution.queue;

import java.time.Duration;

import org.springframework.stereotype.Service;

import com.railcab.reports.execution.queue.repository.ReportLockRepository;
import com.railcab.reports.tenant.TenantContext;

/**
 * Distributed lock for report runs. The key is prefixed with the organization, so two organizations running a report
 * with the same product and report code never block each other. Persistence is the {@link ReportLockRepository} port
 * (MongoDB or PostgreSQL).
 */
@Service
public class ReportLockService {

	private final ReportLockRepository lockRepository;

	public ReportLockService(ReportLockRepository lockRepository) {
		this.lockRepository = lockRepository;
	}

	public boolean tryAcquire(String key, Duration ttl) {
		try {
			return lockRepository.tryAcquire(scoped(key), ttl);
		} catch (RuntimeException e) {
			return false;
		}
	}

	public void release(String key) {
		lockRepository.release(scoped(key));
	}

	private static String scoped(String key) {
		return TenantContext.requireTenantId() + ":" + key;
	}
}
