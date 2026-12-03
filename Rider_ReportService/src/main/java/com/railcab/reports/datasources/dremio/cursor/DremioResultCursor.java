package com.railcab.reports.datasources.dremio.cursor;

import java.util.Iterator;
import java.util.Map;

import com.railcab.reports.datasources.dremio.config.DremioFlightContext;

public class DremioResultCursor implements Iterator<Map<String, Object>>, AutoCloseable {
	private final DremioFlightContext ctx;
	private final Iterator<Map<String, Object>> it;

	public DremioResultCursor(DremioFlightContext ctx, Iterator<Map<String, Object>> it) {
		this.ctx = ctx;
		this.it = it;
	}

	@Override
	public boolean hasNext() {
		return it.hasNext();
	}

	@Override
	public Map<String, Object> next() {
		return it.next();
	}

	@Override
	public void close() {
		try {
			if (it instanceof AutoCloseable ac)
				ac.close(); // closes stream/root
		} catch (Exception ignore) {
		}
		ctx.close(); // closes FlightClient + allocator safely after iteration ends
	}
}
