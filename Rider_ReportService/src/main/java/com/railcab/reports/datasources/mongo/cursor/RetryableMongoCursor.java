package com.railcab.reports.datasources.mongo.cursor;

import java.util.NoSuchElementException;
import java.util.function.Supplier;

import org.bson.Document;
import org.bson.conversions.Bson;
import org.bson.types.ObjectId;

import com.mongodb.MongoCursorNotFoundException;
import com.mongodb.MongoServerUnavailableException;
import com.mongodb.ServerCursor;
import com.mongodb.client.FindIterable;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoCursor;
import com.mongodb.client.model.Filters;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.datasources.exception.MongoRetryExhaustedException;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public class RetryableMongoCursor implements MongoCursor<Document> {

	private final MongoCollection<Document> originalCollection;
	private final Bson baseFilter;
	private final Bson projection;
	private final Bson sort;
	private final Bson hint;
	private final int batchSize;
	private MongoCursor<Document> delegate;
	private ObjectId lastSeenId;
	private boolean closed = false;
	private static final int MAX_RETRIES = 3;

	public RetryableMongoCursor(MongoCollection<Document> collection, Bson baseFilter, Bson projection, Bson sort,
			Bson hint, int batchSize) {
		this.originalCollection = collection;
		this.baseFilter = baseFilter;
		this.projection = projection;
		this.sort = sort;
		this.hint = hint;
		this.batchSize = batchSize;
		this.delegate = createNewCursor(baseFilter);
	}

	// Cursor Interface Implementation
	@Override
	public boolean hasNext() {
		ensureNotClosed();
		return executeWithRetry(() -> {
			boolean hasNext = delegate.hasNext();
			if (!hasNext)
				close();
			return hasNext;
		});
	}

//	@Override
//	public Document next() {
//		ensureNotClosed();
//		if (!hasNext())
//			throw new NoSuchElementException(ReportsConstants.ERR_MONGO_NO_MORE_ELEMENTS);
//
//		Document doc = executeWithRetry(delegate::next);
//		ObjectId id = doc.getObjectId(ReportsConstants.MONGO_ID_FIELD);
//		if (id != null) {
//			lastSeenId = id;
//		}
//		return doc;
//	}

	@Override
	public Document next() {
		ensureNotClosed();
		if (!hasNext())
			throw new NoSuchElementException(ReportsConstants.ERR_MONGO_NO_MORE_ELEMENTS);
		Document doc = executeWithRetry(() -> delegate.next());
		Object rawId = doc.get(ReportsConstants.MONGO_ID_FIELD);
		if (rawId instanceof ObjectId objectId) {
			lastSeenId = objectId;
		}
		else if (rawId instanceof String strId) {
			try {
				lastSeenId = new ObjectId(strId); // if valid hex
			} catch (Exception e) {
				lastSeenId = null;
			}
		}
		return doc;
	}

	@Override
	public Document tryNext() {
		ensureNotClosed();
		Document doc = executeWithRetry(() -> delegate.tryNext());
		if (doc != null) {
			ObjectId id = doc.getObjectId(ReportsConstants.MONGO_ID_FIELD);
			if (id != null)
				lastSeenId = id;
		}
		return doc;
	}

	@Override
	public void close() {
		closed = true;
		safeClose(delegate);
		delegate = null;
	}

	@Override
	public int available() {
		return delegate != null ? delegate.available() : 0;
	}

	@Override
	public void remove() {
		throw new UnsupportedOperationException(ReportsConstants.ERR_MONGO_REMOVE_NOT_SUPPORTED);
	}

	@Override
	public com.mongodb.ServerAddress getServerAddress() {
		return delegate != null ? delegate.getServerAddress() : null;
	}

	// Retry Logic
	private <T> T executeWithRetry(Supplier<T> action) {
		Throwable lastFailure = null;
		for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
			try {
				return action.get();
			} catch (MongoServerUnavailableException | MongoCursorNotFoundException ex) {
				lastFailure = ex;
				log.warn(ReportsConstants.LOG_MONGO_CURSOR_RETRY, attempt);
				recreateCursor();
				if (attempt == MAX_RETRIES) {
					throw ex;
				}
			}
		}
		throw new MongoRetryExhaustedException(
				ReportsConstants.ERR_MONGO_RETRY_EXHAUSTED_PREFIX + MAX_RETRIES
						+ ReportsConstants.ERR_MONGO_RETRY_EXHAUSTED_SUFFIX,
				lastFailure);
	}

	// Cursor Recreation
	private void recreateCursor() {
		safeClose(delegate);
		Bson resumeFilter = (lastSeenId == null) ? baseFilter
				: Filters.and(baseFilter, Filters.gt(ReportsConstants.MONGO_ID_FIELD, lastSeenId));
		this.delegate = createNewCursor(resumeFilter);
	}

	private MongoCursor<Document> createNewCursor(Bson filter) {
		// re-use originalCollection - DO NOT rebind for driver 5.x
		FindIterable<Document> iterable = originalCollection.find(filter).batchSize(batchSize).noCursorTimeout(true);
		if (projection != null) {
			iterable = iterable.projection(projection);
		}
		if (sort != null) {
			iterable = iterable.sort(sort);
		}
		if (hint != null) {
			iterable = iterable.hint(hint);
		}
		return iterable.iterator();
	}

	private void safeClose(MongoCursor<Document> c) {
		try {
			if (c != null)
				c.close();
		} catch (Exception ignored) {
		}
	}

	private void ensureNotClosed() {
		if (closed)
			throw new IllegalStateException(ReportsConstants.ERR_MONGO_CURSOR_CLOSED);
	}

	@Override
	public ServerCursor getServerCursor() {
		// TODO Auto-generated method stub
		return null;
	}
}
