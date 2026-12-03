package com.rider.admin.registry.dto;

import java.util.List;

/** A service (Eureka "application") and its registered instances. */
public record RegistryAppView(String name, List<RegistryInstanceView> instances) {
}
