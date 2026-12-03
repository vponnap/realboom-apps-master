package com.railcab.reports.util.report;

import java.util.Iterator;
import java.util.Map;

import org.bson.Document;

import com.mongodb.client.MongoCursor;

import lombok.Data;

@Data
public class UnifiedDataIterator {

	private MongoCursor<Document> singleCursor;
	private Map<String, MongoCursor<Document>> multiCursors;

	/* -------- NEW (Generic DBs) -------- */
	private Iterator<Map<String, Object>> singleIterator;
	private Map<String, Iterator<Map<String, Object>>> multiIterators;

	private long totalRecords;

	private UnifiedDataIterator() {
	}

	public static UnifiedDataIterator single(MongoCursor<Document> cursor) {
		UnifiedDataIterator ds = new UnifiedDataIterator();
		ds.singleCursor = cursor;
		return ds;
	}

	public static UnifiedDataIterator multi(Map<String, MongoCursor<Document>> cursors) {
		UnifiedDataIterator ds = new UnifiedDataIterator();
		ds.multiCursors = cursors;
		return ds;
	}

	public boolean isMulti() {
		return multiCursors != null && !multiCursors.isEmpty();
	}

	public MongoCursor<Document> getSingleCursor() {
		return singleCursor;
	}

	public Map<String, MongoCursor<Document>> getMultiCursors() {
		return multiCursors;
	}

	public boolean hasData() {

		// ---- Mongo: NEVER touch cursor here ----
		if (singleCursor != null) {
			return true; // cursor existence means query was valid
		}

		if (multiCursors != null && !multiCursors.isEmpty()) {
			return true;
		}

		if (singleIterator != null) {
			return singleIterator.hasNext(); // safe
		}

		if (multiIterators != null && !multiIterators.isEmpty()) {
			return multiIterators.values().stream().anyMatch(Iterator::hasNext);
		}

		return false;
	}

	public void close() {
		if (singleCursor != null)
			singleCursor.close();
		if (multiCursors != null) {
			multiCursors.values().forEach(MongoCursor::close);
		}
		// Generic sources (Dremio, PostgreSQL) hold a connection until their cursor is closed.
		closeIfCloseable(singleIterator);
		if (multiIterators != null) {
			multiIterators.values().forEach(UnifiedDataIterator::closeIfCloseable);
		}
	}

	private static void closeIfCloseable(Iterator<?> iterator) {
		if (iterator instanceof AutoCloseable closeable) {
			try {
				closeable.close();
			} catch (Exception ignored) {
				// closing is best-effort; the consumer has already finished with the data
			}
		}
	}

	// Generic single (Dremio / SQL)
	public static UnifiedDataIterator single(Iterator<Map<String, Object>> iterator) {
		UnifiedDataIterator ds = new UnifiedDataIterator();
		ds.singleIterator = iterator;
		return ds;
	}

	// Generic multi (future-proof)
	public static UnifiedDataIterator multiIterators(Map<String, Iterator<Map<String, Object>>> iterators) {
		UnifiedDataIterator ds = new UnifiedDataIterator();
		ds.multiIterators = iterators;
		return ds;
	}
}
