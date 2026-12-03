package com.railcab.reports.datasources.dremio.cursor;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

import org.apache.arrow.flight.CallOption;
import org.apache.arrow.flight.FlightEndpoint;
import org.apache.arrow.flight.FlightInfo;
import org.apache.arrow.flight.FlightStream;
import org.apache.arrow.flight.Ticket;
import org.apache.arrow.flight.sql.FlightSqlClient;
import org.apache.arrow.vector.FieldVector;
import org.apache.arrow.vector.VectorSchemaRoot;

import com.railcab.reports.constants.ReportsConstants;

/**
 * Streams rows from Dremio Flight. MUST be closed to avoid Arrow memory leaks.
 */
public class DremioFlightIterator implements Iterator<List<Map<String, Object>>>, AutoCloseable {

	private final FlightStream stream;
	private final VectorSchemaRoot root;

	private int rowIndex = 0;
	private int rowCountInBatch = 0;
	private boolean hasBatch = false;
	private final int batchSize;
	private boolean finished = false;

	/**
	 *  Matches: new DremioFlightIterator(ctx.sql(), info, ctx.auth())
	 */
	public DremioFlightIterator(FlightSqlClient sqlClient, FlightInfo info, CallOption[] authOptions, int batchSize) {
		if (info == null || info.getEndpoints().isEmpty()) {
			throw new IllegalArgumentException(ReportsConstants.ERR_DREMIO_NO_ENDPOINTS);
		}

		FlightEndpoint endpoint = info.getEndpoints().get(0);
		Ticket ticket = endpoint.getTicket();

		this.stream = sqlClient.getStream(ticket, authOptions);
		this.root = stream.getRoot();
		this.batchSize = batchSize;
	}

	@Override
	public boolean hasNext() {
		if (finished)
			return false;

		if (!hasBatch || rowIndex >= rowCountInBatch) {
			if (!stream.next()) {
				finished = true;
				return false;
			}
			hasBatch = true;
			rowIndex = 0;
			rowCountInBatch = root.getRowCount();
		}
		return true;
	}

	@Override
	public List<Map<String, Object>> next() {
		if (!hasNext()) {
			throw new NoSuchElementException();
		}
		List<Map<String, Object>> batch = new ArrayList<>(batchSize);
		List<FieldVector> vectors = root.getFieldVectors();
		int maxRows = root.getRowCount();
		while (batch.size() < batchSize && rowIndex < maxRows) {
			Map<String, Object> row = new LinkedHashMap<>();
			for (FieldVector v : vectors) {
				row.put(v.getField().getName(), v.isNull(rowIndex) ? null : v.getObject(rowIndex));
			}
			batch.add(row);
			rowIndex++;
		}
		return batch;
	}

	@Override
	public void close() throws Exception {
		try {
			root.close();
		} finally {
			stream.close();
		}
	}

}
