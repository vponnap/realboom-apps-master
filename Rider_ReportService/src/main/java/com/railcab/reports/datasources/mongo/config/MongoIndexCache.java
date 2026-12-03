package com.railcab.reports.datasources.mongo.config;

import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.bson.Document;

import com.mongodb.client.MongoCollection;

public final class MongoIndexCache {

	private static final Map<String, Boolean> INDEX_CACHE = new ConcurrentHashMap<>();

	private MongoIndexCache() {
	}

	public static boolean hasIndex(MongoCollection<Document> collection, String cacheKey, String fieldName) {

		return INDEX_CACHE.computeIfAbsent(cacheKey, key -> {
			for (Document idx : collection.listIndexes().into(new ArrayList<>())) {
				Document keyDoc = idx.get("key", Document.class);
				if (keyDoc != null && keyDoc.containsKey(fieldName)) {
					return Boolean.TRUE;
				}
			}
			return Boolean.FALSE;
		});
	}
}
