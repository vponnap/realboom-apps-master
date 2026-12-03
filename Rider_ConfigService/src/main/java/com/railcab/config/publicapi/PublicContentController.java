package com.railcab.config.publicapi;

import java.time.Duration;
import java.util.List;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.config.common.CommonResponseObject;
import com.railcab.config.config.ConfigServiceProperties;
import com.railcab.config.content.appversion.AppVersionService;
import com.railcab.config.content.banner.BannerService;
import com.railcab.config.content.faq.FaqService;
import com.railcab.config.support.SupportContactConstants;
import com.railcab.config.support.SupportContactService;
import com.railcab.config.vehicle.VehicleTypeService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * What the mobile apps call (no token). Cheap, read-only and cacheable: every answer carries
 * {@code Cache-Control: max-age=60} (configurable). Parameters that are left out mean "the general case": no
 * audience gives ALL-audience content only, no city gives all-city content only.
 */
@RestController
@RequestMapping("/api/v1/config/public")
@Tag(name = "Public", description = "Open endpoints for the mobile apps.")
public class PublicContentController {

    private final BannerService banners;
    private final FaqService faqs;
    private final AppVersionService versions;
    private final SupportContactService supportContacts;
    private final VehicleTypeService vehicleTypes;
    private final ConfigServiceProperties properties;

    public PublicContentController(BannerService banners, FaqService faqs, AppVersionService versions,
                                   SupportContactService supportContacts, VehicleTypeService vehicleTypes,
                                   ConfigServiceProperties properties) {
        this.banners = banners;
        this.faqs = faqs;
        this.versions = versions;
        this.supportContacts = supportContacts;
        this.vehicleTypes = vehicleTypes;
        this.properties = properties;
    }

    @Operation(summary = "Vehicle types that can be booked",
            description = "Bike, scooty, auto, cabs and the passengers each seats, ordered as the apps list them. With a city only "
                    + "the types available there (the city's own switch, else the type's default); without one the types that are on "
                    + "by default. The caller's organization comes from its signed-in token when there is one, else the shared types.")
    @GetMapping("/vehicle-types")
    public ResponseEntity<CommonResponseObject> vehicleTypes(@RequestParam(required = false) String city) {
        List<PublicVehicleTypeView> available = vehicleTypes.list(city, true).stream().map(PublicVehicleTypeView::of).toList();
        // The answer depends on the caller's organization: cacheable by the app only, never by a shared cache.
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofSeconds(properties.getPublicApi().getCacheMaxAgeSeconds())).cachePrivate())
                .header(HttpHeaders.VARY, HttpHeaders.AUTHORIZATION)
                .body(CommonResponseObject.success(available));
    }

    @Operation(summary = "Active banners", description = "Active, inside their date range, for the city (plus all-city) and audience.")
    @GetMapping("/banners")
    public ResponseEntity<CommonResponseObject> banners(@RequestParam(required = false) String city,
                                                        @RequestParam(required = false) String audience,
                                                        @RequestParam(required = false) String language) {
        return cached(CommonResponseObject.success(banners.visible(audience, city, language)));
    }

    @Operation(summary = "Active FAQs", description = "Language defaults to en.")
    @GetMapping("/faqs")
    public ResponseEntity<CommonResponseObject> faqs(@RequestParam(required = false) String city,
                                                     @RequestParam(required = false) String audience,
                                                     @RequestParam(required = false) String language) {
        return cached(CommonResponseObject.success(faqs.visible(audience, city, language)));
    }

    @Operation(summary = "App version policy",
            description = "minVersion, latestVersion and forceUpdate (computed against current when given).")
    @GetMapping("/app-version")
    public ResponseEntity<CommonResponseObject> appVersion(@RequestParam String app, @RequestParam String platform,
                                                           @RequestParam(required = false) String city,
                                                           @RequestParam(required = false) String current) {
        return cached(versions.publicVersion(app, platform, city, current)
                .map(CommonResponseObject::success)
                .orElseGet(() -> CommonResponseObject.success("No version policy configured", null)));
    }

    @Operation(summary = "Support contacts",
            description = "Helpline phone, email and WhatsApp of the caller's organization (from its signed-in token), "
                    + "else the shared ones; null when not set. Anonymous callers get the shared contacts.")
    @GetMapping(SupportContactConstants.PUBLIC_PATH)
    public ResponseEntity<CommonResponseObject> supportContacts() {
        // The answer depends on the caller's organization: cacheable by the app only, never by a shared cache.
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofSeconds(properties.getPublicApi().getCacheMaxAgeSeconds())).cachePrivate())
                .header(HttpHeaders.VARY, HttpHeaders.AUTHORIZATION)
                .body(CommonResponseObject.success(supportContacts.current()));
    }

    private ResponseEntity<CommonResponseObject> cached(CommonResponseObject body) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofSeconds(properties.getPublicApi().getCacheMaxAgeSeconds())).cachePublic())
                .body(body);
    }
}
