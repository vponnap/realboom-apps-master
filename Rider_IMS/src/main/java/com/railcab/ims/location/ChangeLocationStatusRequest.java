package com.railcab.ims.location;

import com.railcab.ims.location.LocationServiceUseCase.StatusAction;

import jakarta.validation.constraints.NotNull;

public record ChangeLocationStatusRequest(@NotNull StatusAction action, String reason) {
}
