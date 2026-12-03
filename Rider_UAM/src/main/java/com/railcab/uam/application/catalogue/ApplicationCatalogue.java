package com.railcab.uam.application.catalogue;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import com.railcab.uam.enums.UamEnums.ApplicationType;

/**
 * The closed list of applications an organization can create. Adding an application to the platform is a code change
 * here; there are no custom codes. Web apps read this list from {@code GET /api/v1/uam/applications/catalogue} and never
 * hard-code it.
 */
public final class ApplicationCatalogue {

    /** The Pasupu Kumkuma matrimony product (customer app, agent area and operations portal). */
    public static final String PASUPU_KUMKUMA_MATRIMONY_APP = "PASUPU_KUMKUMA_MATRIMONY_APP";

    /** Display name of the matrimony brand; one place to change its spelling. */
    public static final String PASUPU_KUMKUMA_MATRIMONY_NAME = "Pasupu Kumkuma Matrimony";

    /** The BestRide ride-hailing product (customer and driver apps). */
    public static final String BESTRIDE_RIDER_APP = "BESTRIDE_RIDER_APP";

    /** The food delivery product. */
    public static final String FOOD_DELIVER_APP = "FOOD_DELIVER_APP";

    /** The e-commerce product. */
    public static final String ECOMMERCE_APP = "ECOMMERCE_APP";

    /** The centralised wallet shared by the other products. */
    public static final String CENTRALISED_WALLET_APP = "CENTRALISED_WALLET_APP";

    /** Every catalogue entry, in display order. */
    public static final List<ApplicationCatalogueEntry> ENTRIES = List.of(
            new ApplicationCatalogueEntry(PASUPU_KUMKUMA_MATRIMONY_APP, PASUPU_KUMKUMA_MATRIMONY_NAME,
                    "Matrimony customer app, agent area and operations portal.", ApplicationType.WEB, 10, "favorite"),
            new ApplicationCatalogueEntry(BESTRIDE_RIDER_APP, "BestRide Rider",
                    "Ride booking for customers and drivers.", ApplicationType.MOBILE, 20, "local_taxi"),
            new ApplicationCatalogueEntry(FOOD_DELIVER_APP, "Food Delivery",
                    "Food ordering and delivery.", ApplicationType.MOBILE, 30, "restaurant"),
            new ApplicationCatalogueEntry(ECOMMERCE_APP, "E-commerce",
                    "Online shopping and orders.", ApplicationType.WEB, 40, "shopping_cart"),
            new ApplicationCatalogueEntry(CENTRALISED_WALLET_APP, "Centralised Wallet",
                    "Wallet balances, top-ups and payments shared by the other applications.", ApplicationType.WEB, 50,
                    "account_balance_wallet"));

    private ApplicationCatalogue() {
    }

    /** The entry for a code (trimmed, any case), or empty when the code is not in the catalogue. */
    public static Optional<ApplicationCatalogueEntry> find(String code) {
        if (code == null) {
            return Optional.empty();
        }
        String normalized = code.trim().toUpperCase(Locale.ROOT);
        return ENTRIES.stream().filter(entry -> entry.code().equals(normalized)).findFirst();
    }

    /** True when the code (trimmed, any case) is in the catalogue. */
    public static boolean contains(String code) {
        return find(code).isPresent();
    }

    /** The catalogue codes in display order. */
    public static List<String> codes() {
        return ENTRIES.stream().map(ApplicationCatalogueEntry::code).toList();
    }
}
