package com.rider.onboardingservice.vehicletype.adapter.out;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.railcab.resilient.TenantIdPropagation;
import com.rider.onboardingservice.common.OnboardingCommonConstants;
import com.rider.onboardingservice.vehicletype.application.UnknownCityException;
import com.rider.onboardingservice.vehicletype.application.VehicleTypeCatalog;
import com.rider.onboardingservice.vehicletype.application.VehicleTypeCatalogUnavailableException;
import com.rider.onboardingservice.vehicletype.domain.VehicleTypeOption;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Outbound adapter: reads {@code GET /internal/vehicle-types} of Rider_ConfigService with the service token and the
 * organization in {@code X-Tenant-Id}, through {@link ResilientCaller} (a safe read, so retried). Keeps the types that
 * are available (in the city when one is given, else on by default), in Config's order.
 */
public class ConfigVehicleTypeCatalog implements VehicleTypeCatalog {

    private final WebClient webClient;
    private final ResilientCaller caller;
    private final String serviceToken;
    private final ObjectMapper mapper;

    /**
     * @param webClient    client whose base URL is the Config API root ({@code .../api/v1/config})
     * @param caller       resilience wrapper of the Config downstream
     * @param serviceToken value of {@code X-Rider-Service-Token}
     * @param mapper       JSON reader
     */
    public ConfigVehicleTypeCatalog(WebClient webClient, ResilientCaller caller, String serviceToken, ObjectMapper mapper) {
        this.webClient = webClient;
        this.caller = caller;
        this.serviceToken = serviceToken;
        this.mapper = mapper;
    }

    @Override
    public List<VehicleTypeOption> available(String tenantId, String cityCode) {
        JsonNode body;
        try {
            body = caller.callBlocking(() -> {
                WebClient.RequestHeadersSpec<?> spec = webClient.get()
                        .uri(b -> {
                            b.path(ConfigVehicleTypeConstants.PATH);
                            if (cityCode != null) {
                                b.queryParam(ConfigVehicleTypeConstants.PARAM_CITY, cityCode);
                            }
                            return b.build();
                        })
                        .header(OnboardingCommonConstants.SERVICE_TOKEN_HEADER, serviceToken);
                if (tenantId != null && !tenantId.isBlank()) {
                    spec = spec.header(TenantIdPropagation.HEADER, tenantId);
                }
                return spec.retrieve().bodyToMono(String.class).map(this::parse);
            }, Idempotency.SAFE);
        } catch (WebClientResponseException e) {
            if (cityCode != null && e.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                throw new UnknownCityException(cityCode);
            }
            throw new VehicleTypeCatalogUnavailableException("config answered " + e.getStatusCode().value(), e);
        } catch (DownstreamUnavailableException | UncheckedIOException e) {
            throw new VehicleTypeCatalogUnavailableException(e.getMessage(), e);
        }
        return read(body, cityCode != null);
    }

    private JsonNode parse(String text) {
        try {
            return mapper.readTree(text);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The available entries of the envelope, in order; a reply that is not a list is no answer. */
    static List<VehicleTypeOption> read(JsonNode body, boolean byCity) {
        JsonNode list = body == null ? null : body.path(ConfigVehicleTypeConstants.FIELD_RESPONSE_OBJECT);
        if (list == null || !list.isArray()) {
            throw new VehicleTypeCatalogUnavailableException("config vehicle-type reply is not a list", null);
        }
        List<VehicleTypeOption> options = new ArrayList<>();
        for (JsonNode node : list) {
            JsonNode code = node.get(ConfigVehicleTypeConstants.FIELD_CODE);
            if (code == null || !code.isTextual() || code.asText().isBlank() || !isAvailable(node, byCity)) {
                continue;
            }
            String normalized = code.asText().trim().toUpperCase(Locale.ROOT);
            JsonNode name = node.get(ConfigVehicleTypeConstants.FIELD_NAME);
            JsonNode capacity = node.get(ConfigVehicleTypeConstants.FIELD_CAPACITY);
            options.add(new VehicleTypeOption(normalized,
                    name != null && name.isTextual() && !name.asText().isBlank() ? name.asText().trim() : normalized,
                    capacity != null && capacity.isIntegralNumber() ? Math.max(0, capacity.asInt()) : 0));
        }
        return options;
    }

    /** With a city: its {@code availableInCity}; without: the type's {@code active} flag. A missing flag is "not available". */
    private static boolean isAvailable(JsonNode node, boolean byCity) {
        JsonNode flag = node.get(byCity ? ConfigVehicleTypeConstants.FIELD_AVAILABLE_IN_CITY : ConfigVehicleTypeConstants.FIELD_ACTIVE);
        return flag != null && flag.asBoolean(false);
    }
}
