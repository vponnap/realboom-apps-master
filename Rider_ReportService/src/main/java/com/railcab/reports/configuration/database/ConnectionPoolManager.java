package com.railcab.reports.configuration.database;

import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import org.springframework.stereotype.Component;

import com.railcab.reports.constants.ReportsConstants;

import lombok.extern.slf4j.Slf4j;

@Component
@Slf4j
public class ConnectionPoolManager {

	private final ConcurrentHashMap<String, Object> pool = new ConcurrentHashMap<>();

	@SuppressWarnings("unchecked")
	public <T> T getOrCreate(String key, Supplier<T> creator) {
		return (T) pool.computeIfAbsent(key, k -> {
			log.info(ReportsConstants.LOG_POOL_CREATE, k);
			return creator.get();
		});
	}

	public void evict(String key) {
		Object obj = pool.remove(key);
		closeSafely(obj);
	}

	public void evictByPrefix(String prefix) {
		pool.keySet().stream().filter(k -> k.startsWith(prefix)).forEach(this::evict);
	}

	private void closeSafely(Object obj) {
		try {
			if (obj instanceof AutoCloseable ac) {
				ac.close();
			}
		} catch (Exception e) {
			log.warn(ReportsConstants.LOG_POOL_CLOSE_FAILED, e);
		}
	}
}

//Connection pooling is the controlled reuse of expensive, network-ready connections to avoid repeated creation, authentication, and teardown costs.
