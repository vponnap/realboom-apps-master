package com.railcab.reports.datasources.dremio.config;

import java.util.concurrent.atomic.AtomicInteger;

import org.apache.arrow.flight.CallOption;
import org.apache.arrow.flight.FlightClient;
import org.apache.arrow.flight.Location;
import org.apache.arrow.flight.client.ClientCookieMiddleware;
import org.apache.arrow.flight.sql.FlightSqlClient;
import org.apache.arrow.memory.BufferAllocator;
import org.apache.arrow.memory.RootAllocator;
import org.springframework.stereotype.Component;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.datasources.model.DatabaseConfig;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class DremioFlightConnectionFactory {

    private final AtomicInteger activeConnections = new AtomicInteger(0);
    private final AtomicInteger peakActiveConnections = new AtomicInteger(0);
    private final Counter createdCounter;
    private final Counter createFailedCounter;

    public DremioFlightConnectionFactory(MeterRegistry meterRegistry) {
        meterRegistry.gauge("reports.db.pool.active", activeConnections);
        meterRegistry.gauge("reports.db.pool.peak", peakActiveConnections);

        this.createdCounter = Counter.builder("reports.db.connection.created.total")
                .description("Total Dremio Flight connections created")
                .register(meterRegistry);
        this.createFailedCounter = Counter.builder("reports.db.connection.create.failed.total")
                .description("Total Dremio Flight connection create failures")
                .register(meterRegistry);
    }

	public DremioFlightContext create(DatabaseConfig config) {
		//  Read & normalize URL
		String raw = config.getDremioDatabaseUri();
		// Backward compatibility for JDBC-style config
		// jdbc:arrow-flight-sql://host:port/
		if (raw.startsWith(ReportsConstants.DREMIO_JDBC_PREFIX)) {
			raw = raw.substring(ReportsConstants.DREMIO_JDBC_PREFIX.length());
		}
		if (!raw.startsWith(ReportsConstants.DREMIO_FLIGHT_SCHEME)) {
			throw new IllegalArgumentException(ReportsConstants.ERR_DREMIO_FLIGHT_URL_INVALID_PREFIX + raw);
		}
		// Remove scheme
		String cleaned = raw.replace(ReportsConstants.DREMIO_FLIGHT_SCHEME, "");
		// Remove trailing slash if present
		if (cleaned.endsWith("/")) {
			cleaned = cleaned.substring(0, cleaned.length() - 1);
		}
		// Extract host and port
		String[] parts = cleaned.split(":");
		if (parts.length != 2) {
			throw new IllegalArgumentException(ReportsConstants.ERR_DREMIO_FLIGHT_URL_INVALID_PREFIX + raw);
		}
		String host = parts[0];
		int port;
		try {
			port = Integer.parseInt(parts[1]);
		} catch (NumberFormatException e) {
			throw new IllegalArgumentException(ReportsConstants.ERR_DREMIO_FLIGHT_PORT_INVALID_PREFIX + parts[1]);
		}
		// Build Flight Location
//		boolean tls = Boolean.TRUE.equals(config.getUseEncryption());
//		TLS MUST be decided ONLY by port
        boolean tls = (port == ReportsConstants.DREMIO_TLS_PORT_HTTPS || port == ReportsConstants.DREMIO_TLS_PORT_ALT);
		Location location = tls ? Location.forGrpcTls(host, port) : Location.forGrpcInsecure(host, port);
		log.info(ReportsConstants.LOG_DREMIO_FLIGHT_CLIENT_CREATE, host, port, tls);
		try {
			//  Create Flight Client
			BufferAllocator allocator = new RootAllocator(Long.MAX_VALUE);
			FlightClient client = FlightClient.builder(allocator, location).intercept(new ClientCookieMiddleware.Factory())
					.maxInboundMessageSize(ReportsConstants.DREMIO_MAX_INBOUND_BYTES)
					.build();
			// Authenticate
			CallOption token = client.authenticateBasicToken(config.getUsername(), config.getPassword())
					.orElseThrow(() -> new IllegalStateException(ReportsConstants.ERR_DREMIO_AUTH_FAILED));

            int nowActive = activeConnections.incrementAndGet();
            peakActiveConnections.accumulateAndGet(nowActive, Math::max);
            createdCounter.increment();

			//  Return Context
			return new DremioFlightContext(client, new FlightSqlClient(client), token,
                    allocator,
                    () -> activeConnections.updateAndGet(v -> Math.max(0, v - 1)));
        } catch (RuntimeException ex) {
            createFailedCounter.increment();
            throw ex;
		}
	}
}
