package com.rider.rideservice.dto;

/** Static catalog entry for GET /cancellation-reasons — appliesTo: RIDER | DRIVER | BOTH */
public record CancellationReasonDto(String code, String label, String appliesTo) {}
