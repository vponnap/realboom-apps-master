package com.rider.onboardingservice.vehicletype.application;

import com.rider.onboardingservice.dto.FieldType;
import com.rider.onboardingservice.dto.OnboardingSchemaDefinition;
import com.rider.onboardingservice.dto.SchemaField;
import com.rider.onboardingservice.dto.SchemaStep;
import com.rider.onboardingservice.exception.OnboardingException;
import com.rider.onboardingservice.vehicletype.domain.VehicleTypeOption;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Fills the vehicle-type options of an onboarding form from the Config catalogue when the form is served, and checks the
 * submitted vehicle type against the same list.
 *
 * <p>A field is catalogue-backed when its {@code optionsSource} is {@link VehicleTypeOptionsConstants#OPTIONS_SOURCE_VEHICLE_TYPES},
 * or when it is the DRIVER form's {@code vehicleType} SELECT with no source of its own (forms published before the source
 * existed). The list is cached per organization and city for {@code freshFor}; when Config cannot answer, the last list
 * it gave is used however old it is, and when there never was one the caller gets {@link VehicleTypeCatalogUnavailableException}
 * (503), never an empty list. With no catalogue (lookup switched off) the stored options are served and checked as they are.
 */
public class VehicleTypeOptionsService {

    private static final Logger log = LoggerFactory.getLogger(VehicleTypeOptionsService.class);
    private static final Pattern CITY_CODE = Pattern.compile(VehicleTypeOptionsConstants.CITY_CODE_REGEX);

    /** A list as last given by Config and when. */
    private record Cached(List<VehicleTypeOption> options, Instant fetchedAt) {
    }

    private final VehicleTypeCatalog catalog;
    private final Clock clock;
    private final Duration freshFor;
    private final Map<String, Cached> cache = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Cached> eldest) {
            return size() > VehicleTypeOptionsConstants.MAX_CACHED_LISTS;
        }
    };

    /**
     * @param catalog  the Config catalogue, or null when the lookup is switched off
     * @param clock    time source of the cache
     * @param freshFor how long a list is used before Config is asked again
     */
    public VehicleTypeOptionsService(VehicleTypeCatalog catalog, Clock clock, Duration freshFor) {
        this.catalog = catalog;
        this.clock = clock;
        this.freshFor = freshFor;
    }

    /** True when the lookup is on (a catalogue is wired). */
    public boolean enabled() {
        return catalog != null;
    }

    /** True when {@code field} of a {@code typeCode} form takes its options from the catalogue. */
    public static boolean isCatalogueBacked(String typeCode, SchemaField field) {
        if (field == null || field.getType() != FieldType.SELECT) {
            return false;
        }
        if (field.getOptionsSource() != null && !field.getOptionsSource().isBlank()) {
            return VehicleTypeOptionsConstants.OPTIONS_SOURCE_VEHICLE_TYPES.equals(field.getOptionsSource().trim());
        }
        return VehicleTypeOptionsConstants.DRIVER_TYPE.equals(typeCode)
                && VehicleTypeOptionsConstants.VEHICLE_TYPE_FIELD_KEY.equals(field.getKey());
    }

    /**
     * Puts the organization's available vehicle types (codes as options, names as {@code optionLabels}) on every
     * catalogue-backed field of {@code definition}, in place, and returns it. Nothing changes when the lookup is off or
     * the form has no such field (Config is then not called).
     *
     * @param cityCode the applicant's city code, or null/blank for the organization-wide list
     * @throws OnboardingException                    (400) for a malformed city code
     * @throws VehicleTypeCatalogUnavailableException (503) when Config is down and no list was ever loaded
     */
    public OnboardingSchemaDefinition fillOptions(String typeCode, OnboardingSchemaDefinition definition,
                                                  String tenantId, String cityCode) {
        List<SchemaField> fields = catalogueFields(typeCode, definition);
        if (fields.isEmpty() || catalog == null) {
            return definition;
        }
        List<VehicleTypeOption> available = optionsFor(tenantId, normalizeCity(cityCode, true));
        List<String> codes = available.stream().map(VehicleTypeOption::code).toList();
        Map<String, String> labels = new LinkedHashMap<>();
        available.forEach(option -> labels.put(option.code(), option.name()));
        for (SchemaField field : fields) {
            field.setOptionsSource(VehicleTypeOptionsConstants.OPTIONS_SOURCE_VEHICLE_TYPES);
            field.setOptions(new ArrayList<>(codes));
            field.setOptionLabels(new LinkedHashMap<>(labels));
        }
        return definition;
    }

    /**
     * Problems of the answers to the catalogue-backed fields: a code that is not one of the organization's available
     * vehicle types (in the answered city when the form has a {@code cityCode} answer). Blank answers are left to the
     * required-field check. Each problem reads {@code "<label>: is not an available vehicle type"}.
     *
     * @throws VehicleTypeCatalogUnavailableException (503) when Config is down and no list was ever loaded
     */
    public List<String> problems(String typeCode, OnboardingSchemaDefinition definition, Map<String, Object> answers,
                                 String tenantId) {
        List<SchemaField> fields = catalogueFields(typeCode, definition);
        List<String> problems = new ArrayList<>();
        if (fields.isEmpty() || answers == null) {
            return problems;
        }
        List<String> allowed = null;
        for (SchemaField field : fields) {
            Object value = answers.get(field.getKey());
            if (value == null || value.toString().isBlank()) {
                continue;
            }
            List<String> codes;
            if (catalog == null) {
                codes = field.getOptions() == null ? List.of() : field.getOptions();
            } else {
                if (allowed == null) {
                    allowed = allowedCodes(tenantId, answers.get(VehicleTypeOptionsConstants.CITY_ANSWER_KEY));
                }
                codes = allowed;
            }
            String answer = value.toString().trim();
            boolean known = codes.stream().anyMatch(code -> code.equalsIgnoreCase(answer));
            if (!known) {
                String label = field.getLabel() != null ? field.getLabel() : field.getKey();
                problems.add(label + ": " + VehicleTypeOptionsConstants.MSG_NOT_AVAILABLE);
            }
        }
        return problems;
    }

    // ---- internals -----------------------------------------------------------------------------

    /**
     * The city's list, or the organization's when Config does not know the city: the driver app sends the place of the chosen
     * franchise, which need not be a Config city. Same fallback as on submit, so the form opens with what submit accepts.
     */
    private List<VehicleTypeOption> optionsFor(String tenantId, String city) {
        if (city != null) {
            try {
                return available(tenantId, city);
            } catch (UnknownCityException e) {
                log.info("City {} is not in the catalogue; offering the organization-wide vehicle types", city);
            }
        }
        return available(tenantId, null);
    }

    /** Codes valid on submit: the city's list when the answers name a known, well-formed city, else the organization's. */
    private List<String> allowedCodes(String tenantId, Object cityAnswer) {
        String city = cityAnswer == null ? null : normalizeCity(cityAnswer.toString(), false);
        if (city != null) {
            try {
                return codesOf(available(tenantId, city));
            } catch (UnknownCityException e) {
                log.info("Submitted city {} is not in the catalogue; checking the vehicle type organization-wide", city);
            }
        }
        return codesOf(available(tenantId, null));
    }

    private static List<String> codesOf(List<VehicleTypeOption> options) {
        return options.stream().map(VehicleTypeOption::code).toList();
    }

    private List<VehicleTypeOption> available(String tenantId, String city) {
        String key = (tenantId == null ? "" : tenantId) + '|' + (city == null ? "" : city);
        Cached cached;
        synchronized (cache) {
            cached = cache.get(key);
        }
        Instant now = clock.instant();
        if (cached != null && Duration.between(cached.fetchedAt(), now).compareTo(freshFor) < 0) {
            return cached.options();
        }
        try {
            List<VehicleTypeOption> fetched = List.copyOf(catalog.available(tenantId, city));
            synchronized (cache) {
                cache.put(key, new Cached(fetched, now));
            }
            return fetched;
        } catch (VehicleTypeCatalogUnavailableException e) {
            if (cached != null) {
                log.warn("Config vehicle types unavailable ({}); using the list fetched at {}", e.getMessage(), cached.fetchedAt());
                return cached.options();
            }
            log.warn("Config vehicle types unavailable ({}) and no earlier list for organization {}", e.getMessage(), tenantId);
            throw e;
        }
    }

    private static String normalizeCity(String cityCode, boolean strict) {
        if (cityCode == null || cityCode.isBlank()) {
            return null;
        }
        String city = cityCode.trim();
        if (!CITY_CODE.matcher(city).matches()) {
            if (strict) {
                throw new OnboardingException(VehicleTypeOptionsConstants.MSG_CITY_INVALID);
            }
            return null;
        }
        return city.toUpperCase(Locale.ROOT);
    }

    private static List<SchemaField> catalogueFields(String typeCode, OnboardingSchemaDefinition definition) {
        List<SchemaField> fields = new ArrayList<>();
        if (definition == null || definition.getSteps() == null) {
            return fields;
        }
        for (SchemaStep step : definition.getSteps()) {
            if (step == null || step.getFields() == null) {
                continue;
            }
            step.getFields().stream().filter(Objects::nonNull)
                    .filter(field -> isCatalogueBacked(typeCode, field))
                    .forEach(fields::add);
        }
        return fields;
    }
}
