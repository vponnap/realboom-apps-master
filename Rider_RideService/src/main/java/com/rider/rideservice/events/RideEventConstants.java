package com.rider.rideservice.events;

/** Kafka topic names the ride service publishes to. Released names: never change them. */
public final class RideEventConstants {

    public static final String TOPIC_RIDE_CREATED = "ride-created";
    public static final String TOPIC_RIDE_LIFECYCLE = "ride-lifecycle";
    /** One message per completed trip, with its operator and fare (RideCompletedEvent). */
    public static final String TOPIC_RIDE_COMPLETED = "ride-completed";
    /** Prefix of RideCompletedEvent.saleId: the sale's stable key for consumers. */
    public static final String RIDE_COMPLETED_SALE_PREFIX = "ride-completed:";

    private RideEventConstants() {
    }
}
