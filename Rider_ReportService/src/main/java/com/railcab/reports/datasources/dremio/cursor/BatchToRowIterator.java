package com.railcab.reports.datasources.dremio.cursor;

import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

public class BatchToRowIterator implements Iterator<Map<String, Object>> {

	private final Iterator<List<Map<String, Object>>> batchIterator;
	private Iterator<Map<String, Object>> currentBatchIterator;

	public BatchToRowIterator(Iterator<List<Map<String, Object>>> batchIterator) {
		this.batchIterator = batchIterator;
	}

	@Override
	public boolean hasNext() {
		if (currentBatchIterator != null && currentBatchIterator.hasNext()) {
			return true;
		}
		return batchIterator.hasNext(); // ONLY CHECK
	}

	@Override
	public Map<String, Object> next() {
		if (currentBatchIterator == null || !currentBatchIterator.hasNext()) {
			if (!batchIterator.hasNext()) {
				throw new NoSuchElementException();
			}
			currentBatchIterator = batchIterator.next().iterator(); // ADVANCE HERE
		}
		return currentBatchIterator.next();
	}
}
