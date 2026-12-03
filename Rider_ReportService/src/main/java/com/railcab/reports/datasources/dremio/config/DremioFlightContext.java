package com.railcab.reports.datasources.dremio.config;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

import org.apache.arrow.flight.CallOption;
import org.apache.arrow.flight.FlightClient;
import org.apache.arrow.flight.FlightInfo;
import org.apache.arrow.flight.sql.FlightSqlClient;
import org.apache.arrow.memory.BufferAllocator;

import com.railcab.reports.datasources.dremio.cursor.DremioFlightIterator;

import lombok.extern.slf4j.Slf4j;

/**
 * Holds FlightClient + FlightSqlClient + auth options. Does NOT stream data.
 */
@Slf4j
public class DremioFlightContext implements AutoCloseable {

	private final FlightClient flightClient;
	private final FlightSqlClient flightSqlClient;
	private final CallOption[] authOptions;
    private final BufferAllocator allocator;
    private final Runnable onClose;
    private final AtomicBoolean closed = new AtomicBoolean(false);

	public DremioFlightContext(FlightClient flightClient, FlightSqlClient flightSqlClient, CallOption authOption) {
        this(flightClient, flightSqlClient, authOption, null, null);
    }

    public DremioFlightContext(FlightClient flightClient, FlightSqlClient flightSqlClient, CallOption authOption,
            Runnable onClose) {
        this(flightClient, flightSqlClient, authOption, null, onClose);
    }

    public DremioFlightContext(FlightClient flightClient, FlightSqlClient flightSqlClient, CallOption authOption,
            BufferAllocator allocator, Runnable onClose) {
		this.flightClient = Objects.requireNonNull(flightClient, "flightClient");
		this.flightSqlClient = Objects.requireNonNull(flightSqlClient, "flightSqlClient");
		this.authOptions = new CallOption[] { authOption };
        this.allocator = allocator;
        this.onClose = onClose;
	}

	public FlightSqlClient sql() {
		return flightSqlClient;
	}

	public CallOption[] auth() {
		return authOptions;
	}

	@Override
	public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
		try {
			flightClient.close();
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
        } catch (Exception e) {
            // Arrow reports minor residual memory on close (internal gRPC buffers) —
            // log as warning so it does not corrupt the business response.
            log.warn("FlightClient close reported residual Arrow memory: {}", e.getMessage());
        } finally {
            try {
                if (allocator != null) {
                    allocator.close();
                }
            } catch (Exception ignored) {
            }
            if (onClose != null) {
                onClose.run();
            }
		}
	}

	/**
	 * SINGLE place where iterator is created
	 */
	public DremioFlightIterator openIterator(FlightInfo info) {
		return new DremioFlightIterator(flightSqlClient, info, authOptions,5000);
	}
}
