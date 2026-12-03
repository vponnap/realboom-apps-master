package com.railcab.reports.execution;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import com.railcab.reports.tenant.TenantContext;

/**
 * Redis read cache in front of the configuration stores (system configuration, report configuration, templates, custom
 * fields).
 *
 * <p>Differences from the original service, all deliberate:
 * <ul>
 *   <li>It is a cache only. The original also wrote and deleted through MongoDB directly, which bypassed the repository
 *       ports (so the relational profile did not work) and physically removed a record that the caller had just
 *       soft-deleted. Persistence is now the repositories' job alone; {@link #create}, {@link #update} and
 *       {@link #delete} only refresh or evict the cached copy.</li>
 *   <li>Keys carry the organization ({@code <tenant>::<collection>::<id>}), so one organization can never be served another
 *       organization's cached record, even by guessing an id.</li>
 *   <li>Nothing is preloaded at start-up: the original loaded whole collections of every customer into Redis; entries are
 *       now cached on first use by the organization that reads them.</li>
 * </ul>
 */
@Service
public class ReportRedisService {

	private static final Logger log = LoggerFactory.getLogger(ReportRedisService.class);

	private final RedisTemplate<String, Object> redisTemplate;

	public ReportRedisService(RedisTemplate<String, Object> redisTemplate) {
		this.redisTemplate = redisTemplate;
	}

	private String buildKey(String collection, String id) {
		return TenantContext.requireTenantId() + "::" + collection + "::" + id;
	}

	/** The cached copy, or null on a miss (callers then read the repository and call {@link #create}). */
	public <T> T getById(String collection, String id, Class<T> clazz) {
		String key = buildKey(collection, id);
		Object cached = redisTemplate.opsForValue().get(key);
		if (cached != null) {
			log.debug("Cache HIT: {}", key);
			return clazz.cast(cached);
		}
		log.debug("Cache MISS: {}", key);
		return null;
	}

	/** Caches {@code entity} (already persisted by the caller). */
	public <T> T create(String collection, T entity, String id) {
		redisTemplate.opsForValue().set(buildKey(collection, id), entity);
		return entity;
	}

	/** Refreshes the cached copy of {@code entity} (already persisted by the caller). */
	public <T> T update(String collection, T entity, String id) {
		redisTemplate.opsForValue().set(buildKey(collection, id), entity);
		return entity;
	}

	/** Evicts the cached copy; the record itself is not touched. */
	public <T> void delete(String collection, String id, Class<T> clazz) {
		redisTemplate.delete(buildKey(collection, id));
	}
}
