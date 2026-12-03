package com.rider.admin.ride.source;


import com.rider.admin.shared.money.Money;
import com.rider.admin.integration.ride.RideServiceClient;
import com.rider.admin.ride.dto.BookingRideView;
import com.rider.admin.shared.dto.PageResponse;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.shared.time.TolerantTimestamps;
import com.rider.admin.shared.money.Amounts;
import com.rider.admin.shared.money.MoneyProperties;
import org.bson.Document;
import org.bson.types.Decimal128;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Mongo mode (rider.admin.persistence.type=mongo, default): the legacy bookings Mongo
 * ride_requests / trip_history collections -- the original Admin ride behaviour, unchanged.
 * Reads still honour rider.ride.authoritative-source (RideService API when true).
 */
@Component
@ConditionalOnProperty(prefix = "rider.admin.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
public class MongoRideAdminSource implements RideAdminSource {

    private final MongoTemplate bookingsMongoTemplate;
    private final RideServiceClient rideServiceClient;
    private final boolean authoritativeSource;
    private final Clock legacyClock;
    private final MoneyProperties money;

    public MongoRideAdminSource(@Qualifier("bookingsMongoTemplate") MongoTemplate bookingsMongoTemplate,
                       RideServiceClient rideServiceClient,
                       @Value("${rider.ride.authoritative-source:true}") boolean authoritativeSource,
                       Clock legacyClock,
                       MoneyProperties money) {
        this.legacyClock = legacyClock;
        this.money = money;
        this.bookingsMongoTemplate = bookingsMongoTemplate;
        this.rideServiceClient = rideServiceClient;
        this.authoritativeSource = authoritativeSource;
    }

    @Override
    public PageResponse<BookingRideView> findAll(String driverId, String userId, String status,
                                                 String vehicleType, Instant from, Instant to,
                                                 int page, int size) {
        if (authoritativeSource) {
            Map<String, Object> parameters = new HashMap<>();
            parameters.put("driverId", driverId);
            parameters.put("customerId", userId);
            parameters.put("status", status);
            parameters.put("vehicleType", vehicleType);
            parameters.put("from", from);
            parameters.put("to", to);
            parameters.put("page", page);
            parameters.put("size", size);
            return rideServiceClient.findAll(parameters);
        }
        List<BookingRideView> rides = new ArrayList<>();
        Set<String> seenRideIds = new HashSet<>();

        for (Document ride : bookingsMongoTemplate.find(new Query(), Document.class, "ride_requests")) {
            BookingRideView view = toView(ride, "ride_requests");
            if (matches(view, driverId, userId, status, vehicleType, from, to)) {
                rides.add(view);
                seenRideIds.add(view.getRideId());
            }
        }

        for (Document trip : bookingsMongoTemplate.find(new Query(), Document.class, "trip_history")) {
            BookingRideView view = toView(trip, "trip_history");
            if (view.getRideId() != null && seenRideIds.contains(view.getRideId())) {
                continue;
            }
            if (matches(view, driverId, userId, status, vehicleType, from, to)) {
                rides.add(view);
            }
        }

        rides.sort(Comparator.comparing(
                BookingRideView::getCreatedAt,
                Comparator.nullsLast(Comparator.reverseOrder())
        ));

        int safePage = Math.max(page, 0);
        int safeSize = Math.max(size, 1);
        int fromIndex = Math.min(safePage * safeSize, rides.size());
        int toIndex = Math.min(fromIndex + safeSize, rides.size());
        var pageable = PageRequest.of(safePage, safeSize, Sort.by("createdAt").descending());
        return PageResponse.of(new PageImpl<>(rides.subList(fromIndex, toIndex), pageable, rides.size()));
    }

    @Override
    public BookingRideView findById(String id) {
        if (authoritativeSource) {
            return rideServiceClient.findById(id);
        }
        Document ride = findRideRequest(id);
        if (ride != null) {
            return toView(ride, "ride_requests");
        }

        Document trip = findTripHistory(id);
        if (trip != null) {
            return toView(trip, "trip_history");
        }

        throw riderException.notFound("Booking ride");
    }

    @Override
    public BookingRideView overrideFare(String id, Money newFare, String reason, String adminUserId) {
        if (authoritativeSource) {
            return rideServiceClient.overrideFare(id, newFare, reason, adminUserId);
        }
        Document ride = requireRideRequest(id);
        String status = string(ride, "status");
        if (!"COMPLETED".equals(status)) {
            throw riderException.badRequest("Fare can only be overridden for completed rides");
        }

        updateRideAndTrip(id, new Update()
                .set("totalAmount", decimal(newFare))
                .set("totalAmountCurrency", Money.codeOf(newFare))
                .set("fareOverridden", true)
                .set("overriddenFare", decimal(newFare))
                .set("overriddenFareCurrency", Money.codeOf(newFare))
                .set("overrideReason", reason)
                .set("overriddenBy", adminUserId));
        return findById(id);
    }

    @Override
    public BookingRideView overrideCancellationFee(String id, Money fee, String reason, String adminUserId) {
        if (authoritativeSource) {
            return rideServiceClient.overrideCancellationFee(id, fee, reason, adminUserId);
        }
        Document ride = requireRideRequest(id);
        if (!"CANCELLED".equals(string(ride, "status"))) {
            throw riderException.badRequest("Cancellation fee can only be overridden for cancelled rides");
        }
        updateRideAndTrip(id, new Update()
                .set("cancellationFee", decimal(fee))
                .set("cancellationFeeCurrency", Money.codeOf(fee))
                .set("cancellationFeeReason", reason)
                .set("cancellationFeeBy", adminUserId));
        return findById(id);
    }

    @Override
    public BookingRideView forceComplete(String id, String reason, Money overrideFare, String adminUserId) {
        if (authoritativeSource) {
            return rideServiceClient.forceComplete(id, overrideFare, reason, adminUserId);
        }
        requireRideRequest(id);
        Update update = new Update()
                .set("status", "COMPLETED")
                .set("completedAt", LocalDateTime.now(legacyClock));
        if (overrideFare != null) {
            update.set("totalAmount", decimal(overrideFare))
                    .set("totalAmountCurrency", overrideFare.code())
                    .set("fareOverridden", true)
                    .set("overriddenFare", decimal(overrideFare))
                    .set("overriddenFareCurrency", overrideFare.code())
                    .set("overrideReason", reason)
                    .set("overriddenBy", adminUserId);
        }
        updateRideAndTrip(id, update);
        return findById(id);
    }

    @Override
    public BookingRideView reassign(String id, String newDriverId, String reason, String adminUserId) {
        if (authoritativeSource) {
            return rideServiceClient.reassign(id, newDriverId, reason, adminUserId);
        }
        Document driver = bookingsMongoTemplate.findById(newDriverId, Document.class, "drivers");
        if (driver == null) {
            throw riderException.notFound("Booking driver");
        }
        requireRideRequest(id);

        Update update = new Update()
                .set("driverId", newDriverId)
                .set("vehicleNumber", string(driver, "vehicleNumber"))
                .set("vehicleModel", string(driver, "vehicleModel"))
                .set("vehicleType", string(driver, "vehicleType"))
                .set("status", "DRIVER_ASSIGNED")
                .set("adminReassignReason", reason)
                .set("adminReassignedBy", adminUserId);
        updateRideAndTrip(id, update);
        return findById(id);
    }

    @Override
    public BookingRideView cancel(String id, String reason, String adminUserId) {
        if (authoritativeSource) {
            return rideServiceClient.cancel(id, reason, adminUserId);
        }
        requireRideRequest(id);
        Update update = new Update()
                .set("status", "CANCELLED")
                .set("cancelReason", reason)
                .set("cancelledBy", adminUserId)
                .set("cancelledAt", LocalDateTime.now(legacyClock));
        updateRideAndTrip(id, update);
        return findById(id);
    }

    private void updateRideAndTrip(String rideId, Update update) {
        bookingsMongoTemplate.updateFirst(Query.query(Criteria.where("_id").is(rideId)), update, "ride_requests");
        bookingsMongoTemplate.updateFirst(Query.query(Criteria.where("rideId").is(rideId)), update, "trip_history");
    }

    private Document requireRideRequest(String id) {
        Document ride = findRideRequest(id);
        if (ride == null) {
            throw riderException.notFound("Booking ride");
        }
        return ride;
    }

    private Document findRideRequest(String id) {
        return bookingsMongoTemplate.findOne(Query.query(Criteria.where("_id").is(id)), Document.class, "ride_requests");
    }

    private Document findTripHistory(String id) {
        Query query = new Query(new Criteria().orOperator(
                Criteria.where("_id").is(id),
                Criteria.where("rideId").is(id)
        ));
        return bookingsMongoTemplate.findOne(query, Document.class, "trip_history");
    }

    private boolean matches(BookingRideView ride, String driverId, String userId, String status,
                            String vehicleType, Instant from, Instant to) {
        if (driverId != null && !driverId.isBlank() && !driverId.equals(ride.getDriverId())) {
            return false;
        }
        if (userId != null && !userId.isBlank() && !userId.equals(ride.getUserId())) {
            return false;
        }
        if (vehicleType != null && !vehicleType.isBlank() && !vehicleType.equals(ride.getVehicleType())) {
            return false;
        }
        if (status != null && !status.isBlank() && !statusMatches(status, ride.getStatus())) {
            return false;
        }
        Instant created = toInstant(ride.getCreatedAt());
        if (from != null && created != null && created.isBefore(from)) {
            return false;
        }
        return to == null || created == null || !created.isAfter(to);
    }

    private boolean statusMatches(String requested, String actualUiStatus) {
        String normalized = requested.trim().toLowerCase();
        if (normalized.equals(actualUiStatus)) {
            return true;
        }
        return switch (normalized) {
            case "driver_assigned", "started" -> "in_progress".equals(actualUiStatus);
            case "cancelled", "cancelled_by_user", "cancelled_by_driver", "cancelled_by_admin" -> "cancelled".equals(actualUiStatus);
            default -> normalized.equalsIgnoreCase(actualUiStatus);
        };
    }

    private BookingRideView toView(Document source, String collection) {
        String rideId = "trip_history".equals(collection) ? string(source, "rideId") : id(source);
        if (rideId == null) {
            rideId = string(source, "id");
        }

        String userId = string(source, "userId");
        String driverId = string(source, "driverId");
        Document user = userId == null ? null : bookingsMongoTemplate.findById(userId, Document.class, "users");
        Document driver = driverId == null ? null : bookingsMongoTemplate.findById(driverId, Document.class, "drivers");
        String rawStatus = string(source, "status");
        LocalDateTime createdAt = "trip_history".equals(collection)
                ? date(source, "timestamp")
                : date(source, "createdAt");

        return BookingRideView.builder()
                .rideId(rideId)
                .userId(userId)
                .driverId(driverId)
                .user(toPerson(userId, user, false))
                .driver(toPerson(driverId, driver, true))
                .pickupLocation(string(source, "pickupLocation"))
                .dropLocation(string(source, "dropLocation"))
                .pickupLat(number(source, "pickupLat"))
                .pickupLng(number(source, "pickupLng"))
                .dropLat(number(source, "dropLat"))
                .dropLng(number(source, "dropLng"))
                .distanceKm(number(source, "distanceKm"))
                .vehicleType(string(source, "vehicleType"))
                .vehicleNumber(coalesce(string(source, "vehicleNumber"), string(driver, "vehicleNumber")))
                .vehicleModel(coalesce(string(source, "vehicleModel"), string(driver, "vehicleModel")))
                .fareAmount(stored(source, "fareAmount"))
                .tipAmount(stored(source, "tipAmount"))
                .totalAmount(stored(source, "totalAmount"))
                .status(toUiStatus(rawStatus))
                .otpVerified(bool(source, "otpVerified"))
                .createdAt(createdAt)
                .startedAt(date(source, "startedAt"))
                .completedAt(date(source, "completedAt"))
                .cancelledAt(date(source, "cancelledAt"))
                .cancellationReason(string(source, "cancelReason"))
                .fareOverridden(bool(source, "fareOverridden"))
                .overriddenFare(stored(source, "overriddenFare"))
                .overrideReason(string(source, "overrideReason"))
                .source(collection)
                .scheduledAt(date(source, "scheduledAt"))
                .pnrNumber(string(source, "pnrNumber"))
                .trainNumber(string(source, "trainNumber"))
                .arrivalStation(string(source, "arrivalStation"))
                .notes(string(source, "notes"))
                .build();
    }

    private BookingRideView.Person toPerson(String id, Document source, boolean driver) {
        if (id == null) {
            return null;
        }
        return BookingRideView.Person.builder()
                .id(id)
                .name(coalesce(string(source, "name"), string(source, "fullName"), "Unknown"))
                .phone(string(source, "phoneNumber"))
                .email(string(source, "email"))
                .vehicleNumber(driver ? string(source, "vehicleNumber") : null)
                .vehicleModel(driver ? string(source, "vehicleModel") : null)
                .build();
    }

    private String toUiStatus(String status) {
        if (status == null) {
            return "pending";
        }
        return switch (status) {
            case "PENDING" -> "pending";
            case "SCHEDULED" -> "scheduled";
            case "DRIVER_ASSIGNED", "STARTED" -> "in_progress";
            case "COMPLETED" -> "completed";
            case "CANCELLED", "CANCELLED_BY_USER", "CANCELLED_BY_DRIVER", "CANCELLED_BY_ADMIN" -> "cancelled";
            default -> status.toLowerCase();
        };
    }

    private String string(Document document, String key) {
        if (document == null) {
            return null;
        }
        Object value = document.get(key);
        return value == null ? null : String.valueOf(value);
    }

    private String id(Document document) {
        if (document == null) {
            return null;
        }
        Object value = document.get("_id");
        return value == null ? null : String.valueOf(value);
    }

    /**
     * An amount as written into the legacy ride documents: a BSON Decimal128, so it stays an exact number (Spring Data
     * would otherwise write a BigDecimal as text, which the bookings app and range queries cannot read as a number).
     */
    private static Decimal128 decimal(Money amount) {
        return amount == null ? null : new Decimal128(amount.value());
    }

    /** A stored legacy amount with its stored currency (the deployment currency when the document has none). */
    private Money stored(Document source, String field) {
        String code = string(source, field + "Currency");
        return Money.ofNullable(Amounts.of(source.get(field)), code != null ? code : money.getCurrency());
    }

    private Double number(Document document, String key) {
        if (document == null) {
            return null;
        }
        Object value = document.get(key);
        return value instanceof Number number ? number.doubleValue() : null;
    }

    private Boolean bool(Document document, String key) {
        if (document == null) {
            return null;
        }
        Object value = document.get(key);
        return value instanceof Boolean bool ? bool : null;
    }

    private LocalDateTime date(Document document, String key) {
        if (document == null) {
            return null;
        }
        ZoneId legacyZone = legacyClock.getZone();
        return TolerantTimestamps.toLegacyLocalDateTime(document.get(key), legacyZone, legacyZone);
    }

    private Instant toInstant(LocalDateTime value) {
        return value == null ? null : value.atZone(legacyClock.getZone()).toInstant();
    }

    private String coalesce(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }
}
