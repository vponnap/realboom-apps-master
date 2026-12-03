# Rider integration runtime

Start the shared local infrastructure from the repository root:

```powershell
docker compose -f docker-compose.integration.yml up -d
```

The stack exposes PostgreSQL on `localhost:5432`, Redis on `localhost:6379`, and Kafka on
`localhost:9092`. The PostgreSQL initialization script creates a separate database for every
service. Each service applies its own Flyway migrations; no service writes another service's
tables.

Run Ride, Dispatch, Payment, Location, and AdminAPI with the `local` profile. Run NMS with
`SPRING_PROFILES_ACTIVE=local,postgres`. For local development all participating services use
`RIDER_INTERNAL_SERVICE_TOKEN=local-rider-service-token`. In staging and production the variable
is required and must contain the same secret in RideService, DispatchService, PaymentService, and
AdminAPI.

The event flow is:

1. RideService commits the ride and its outbox record in one PostgreSQL transaction.
2. The outbox publishes `ride-created`, lifecycle, notification, and payment events to Kafka.
3. Dispatch and NMS retry failed records and route exhausted records to dead-letter topics.
4. Driver GPS is stored in LocationService Redis and active-ride updates are relayed through
   RideService Redis pub/sub to authenticated STOMP subscribers.
5. AdminAPI reads live ride state from RideService PostgreSQL; AdminWeb refreshes the projection
   every five seconds.

Mobile service origins can be supplied at build time with `--dart-define`:

```text
RIDER_BOOKING_ORIGIN
RIDER_RIDE_SERVICE_ORIGIN
RIDER_RIDE_SERVICE_BASE_URL
RIDER_RIDE_WEBSOCKET_URL
RIDER_DISPATCH_SERVICE_ORIGIN
RIDER_LOCATION_SERVICE_ORIGIN
RIDER_NMS_ORIGIN
```

For direct RideService access, set only `RIDER_RIDE_SERVICE_ORIGIN`. For gateway access, set
`RIDER_RIDE_SERVICE_BASE_URL=https://gateway.example/api/rider/ride` and
`RIDER_RIDE_WEBSOCKET_URL=wss://gateway.example/api/rider/ride/v1/ws`.
