package com.railcab.train.irctc;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Ports ../Backend/src/services/irctc.ts's in-process {@code TTLCache<V>}
 * class — a bare key/value map with a fixed per-instance TTL. Hand-rolled
 * rather than pulling in Caffeine (not currently a dependency of this
 * project) since the shape needed is trivially small: get/set/delete/clear
 * with lazy expiry-on-read, exactly like the Node original.
 */
public class IrctcCache<V> {

	private record Entry<V>(V value, long expiresAtNanos) {
	}

	private final Map<String, Entry<V>> cache = new ConcurrentHashMap<>();
	private final long ttlNanos;

	public IrctcCache(Duration ttl) {
		this.ttlNanos = ttl.toNanos();
	}

	public V get(String key) {
		Entry<V> entry = cache.get(key);
		if (entry == null) return null;
		if (System.nanoTime() > entry.expiresAtNanos()) {
			cache.remove(key);
			return null;
		}
		return entry.value();
	}

	public void set(String key, V value) {
		cache.put(key, new Entry<>(value, System.nanoTime() + ttlNanos));
	}

	public void delete(String key) {
		cache.remove(key);
	}

	public void clear() {
		cache.clear();
	}
}
