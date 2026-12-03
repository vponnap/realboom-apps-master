package com.railcab.franchise.domain.legal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.legal.LegalProfileDraft.AddressDraft;
import com.railcab.franchise.domain.legal.LegalProfileDraft.TaxIdDraft;

/** The legal profile rules: normalisation, every tax type, postal rules per country, duplicates and limits. */
class LegalProfileRulesTest {

    private static LegalProfileDraft draft(List<TaxIdDraft> taxIds, List<AddressDraft> addresses) {
        return new LegalProfileDraft("private_company", "Acme Mobility Pvt Ltd", "Acme Rides", "U12345KA2020PTC123456", "in", true,
                taxIds, addresses, null);
    }

    private static LegalProfileDraft withTax(String type, String value) {
        return draft(List.of(new TaxIdDraft(type, value)), List.of());
    }

    private static LegalProfileDraft withAddress(AddressDraft address) {
        return draft(List.of(), List.of(address));
    }

    private static AddressDraft address(String country, String region, String postalCode) {
        return new AddressDraft("REGISTERED", "12 MG Road", null, "City", region, postalCode, country);
    }

    private static void assertBroken(LegalProfileDraft draft, String field, String key) {
        assertThatThrownBy(() -> LegalProfileRules.normalise(draft))
                .isInstanceOfSatisfying(LegalProfileValidationException.class, e -> {
                    assertThat(e.field()).isEqualTo(field);
                    assertThat(e.messageKey()).isEqualTo(key);
                    assertThat(e.kind()).isEqualTo(FranchiseException.Kind.INVALID);
                });
    }

    @Test
    void aFullProfileIsNormalised() {
        LegalProfile p = LegalProfileRules.normalise(new LegalProfileDraft("  private_company ", "  Acme Mobility Pvt Ltd ", "   ",
                " U12345KA2020PTC123456 ", " in ", null,
                List.of(new TaxIdDraft(" pan ", " abcde 1234 f "), new TaxIdDraft("gstin", "29abcde1234f1z5")),
                List.of(new AddressDraft(" registered ", " 12 MG Road ", "", " Bengaluru ", " Karnataka ", " 560001 ", " in "),
                        new AddressDraft("operating", "1 High St", "Floor 2", "London", null, " sw1a 1aa ", "gb")), 7L));

        assertThat(p.entityType()).isEqualTo(LegalEntityType.PRIVATE_COMPANY);
        assertThat(p.legalName()).isEqualTo("Acme Mobility Pvt Ltd");
        assertThat(p.tradingName()).isNull();
        assertThat(p.registrationNumber()).isEqualTo("U12345KA2020PTC123456");
        assertThat(p.registrationCountry()).isEqualTo("IN");
        assertThat(p.taxRegistered()).isFalse();
        assertThat(p.taxIds()).containsExactly(new LegalProfile.TaxId(TaxIdType.PAN, "ABCDE1234F"),
                new LegalProfile.TaxId(TaxIdType.GSTIN, "29ABCDE1234F1Z5"));
        assertThat(p.addresses()).containsExactly(
                new LegalProfile.Address(AddressKind.REGISTERED, "12 MG Road", null, "Bengaluru", "Karnataka", "560001", "IN"),
                new LegalProfile.Address(AddressKind.OPERATING, "1 High St", "Floor 2", "London", null, "SW1A 1AA", "GB"));
        assertThat(p.version()).isNull();
        assertThat(p.updatedAt()).isNull();
    }

    @Test
    void anEmptyDraftIsAnEmptyProfile() {
        LegalProfile p = LegalProfileRules.normalise(new LegalProfileDraft(null, " ", null, "", null, null, null, null, null));
        assertThat(p.entityType()).isNull();
        assertThat(p.legalName()).isNull();
        assertThat(p.registrationNumber()).isNull();
        assertThat(p.taxRegistered()).isFalse();
        assertThat(p.taxIds()).isEmpty();
        assertThat(p.addresses()).isEmpty();
        assertThat(LegalProfileRules.normalise(null)).isEqualTo(LegalProfile.empty());
    }

    @Test
    void everyEntityTypeIsAcceptedAndAnUnknownOneIsRefused() {
        for (LegalEntityType type : LegalEntityType.values()) {
            assertThat(LegalProfileRules.normalise(new LegalProfileDraft(type.name().toLowerCase(), null, null, null, null, true, null, null, null))
                    .entityType()).isEqualTo(type);
        }
        assertBroken(new LegalProfileDraft("TRUST", null, null, null, null, null, null, null, null), "entityType",
                LegalProfileConstants.INVALID_ENTITY_TYPE);
    }

    @Test
    void textLimitsAreEnforced() {
        String a201 = "a".repeat(201);
        assertThat(LegalProfileRules.normalise(new LegalProfileDraft(null, "a".repeat(200), "b".repeat(200), "1".repeat(50), null, null,
                null, null, null)).legalName()).hasSize(200);
        assertBroken(new LegalProfileDraft(null, a201, null, null, null, null, null, null, null), "legalName", LegalProfileConstants.TOO_LONG);
        assertBroken(new LegalProfileDraft(null, null, a201, null, null, null, null, null, null), "tradingName", LegalProfileConstants.TOO_LONG);
        assertBroken(new LegalProfileDraft(null, null, null, "1".repeat(51), null, null, null, null, null), "registrationNumber",
                LegalProfileConstants.TOO_LONG);
    }

    @Test
    void theRegistrationNumberMustHaveTheAllowedShape() {
        assertThat(LegalProfileRules.normalise(new LegalProfileDraft(null, null, null, "AB 12/3-4.5", null, null, null, null, null))
                .registrationNumber()).isEqualTo("AB 12/3-4.5");
        assertBroken(new LegalProfileDraft(null, null, null, "-123", null, null, null, null, null), "registrationNumber",
                LegalProfileConstants.INVALID_REGISTRATION_NUMBER);
        assertBroken(new LegalProfileDraft(null, null, null, "12#3", null, null, null, null, null), "registrationNumber",
                LegalProfileConstants.INVALID_REGISTRATION_NUMBER);
    }

    @Test
    void theRegistrationCountryMustBeAnIsoCode() {
        assertThat(LegalProfileRules.normalise(new LegalProfileDraft(null, null, null, null, "ae", null, null, null, null))
                .registrationCountry()).isEqualTo("AE");
        assertBroken(new LegalProfileDraft(null, null, null, null, "XX", null, null, null, null), "registrationCountry",
                LegalProfileConstants.INVALID_COUNTRY);
        assertBroken(new LegalProfileDraft(null, null, null, null, "IND", null, null, null, null), "registrationCountry",
                LegalProfileConstants.INVALID_COUNTRY);
        assertThat(LegalProfileRules.isCountry(null)).isFalse();
    }

    @ParameterizedTest(name = "{0} {1} -> {2}")
    @CsvSource({
            "PAN, abcde1234f, ABCDE1234F",
            "GSTIN, 29ABCDE1234F1Z5, 29ABCDE1234F1Z5",
            "TAN, ABCD12345E, ABCD12345E",
            "TRN, 100 123 456 789 003, 100123456789003",
            "VAT_SA, 300000000000003, 300000000000003",
            "VAT_GB, GB123456789, GB123456789",
            "VAT_GB, 123456789012, 123456789012",
            "VAT_GB, gbgd123, GBGD123",
            "VAT_GB, HA123, HA123",
            "CRN_GB, 12345678, 12345678",
            "CRN_GB, sc123456, SC123456",
            "EIN, 12-3456789, 12-3456789",
            "EIN, 123456789, 123456789",
            "TAX_ID, de 123/456.78-9, DE123/456.78-9",
            "tax_id, ABC, ABC"
    })
    void validTaxIdsAreAcceptedAndNormalised(String type, String value, String expected) {
        LegalProfile p = LegalProfileRules.normalise(withTax(type, value));
        assertThat(p.taxIds()).singleElement().satisfies(t -> {
            assertThat(t.type().name()).isEqualTo(type.toUpperCase());
            assertThat(t.value()).isEqualTo(expected);
        });
    }

    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({
            "PAN, ABCD1234F",
            "PAN, ABCDE12345",
            "GSTIN, 29ABCDE1234F0Z5",
            "GSTIN, 29ABCDE1234F1X5",
            "TAN, ABC123456E",
            "TRN, 10012345678900",
            "VAT_SA, 300000000000004",
            "VAT_SA, 200000000000003",
            "VAT_GB, GB12345678",
            "VAT_GB, XX123456789",
            "CRN_GB, 1234567",
            "CRN_GB, S1234567",
            "EIN, 12--3456789",
            "EIN, 1234567",
            "TAX_ID, AB",
            "TAX_ID, -ABC",
            "TAX_ID, AB#C"
    })
    void invalidTaxIdsAreRefused(String type, String value) {
        assertBroken(withTax(type, value), "taxIds[0].value", LegalProfileConstants.INVALID_TAX_ID);
    }

    @Test
    void aTaxIdWithoutValueOrWithAnUnknownTypeIsRefused() {
        assertBroken(withTax("PAN", "   "), "taxIds[0].value", LegalProfileConstants.INVALID_TAX_ID);
        assertBroken(withTax("PAN", null), "taxIds[0].value", LegalProfileConstants.INVALID_TAX_ID);
        assertBroken(withTax("SSN", "123"), "taxIds[0].type", LegalProfileConstants.INVALID_TAX_TYPE);
        assertBroken(withTax(null, "ABCDE1234F"), "taxIds[0].type", LegalProfileConstants.INVALID_TAX_TYPE);
        assertBroken(draft(Arrays.asList((TaxIdDraft) null), List.of()), "taxIds[0].type", LegalProfileConstants.INVALID_TAX_TYPE);
    }

    @Test
    void aTaxTypeMayAppearOnlyOnce() {
        assertBroken(draft(List.of(new TaxIdDraft("PAN", "ABCDE1234F"), new TaxIdDraft("pan", "ZZZZZ9999Z")), List.of()),
                "taxIds[1].type", LegalProfileConstants.DUPLICATE_TAX_TYPE);
    }

    @Test
    void atMostTenTaxIds() {
        List<TaxIdDraft> nine = new ArrayList<>();
        for (TaxIdType t : TaxIdType.values()) {
            nine.add(new TaxIdDraft(t.name(), sample(t)));
        }
        assertThat(LegalProfileRules.normalise(draft(nine, List.of())).taxIds()).hasSize(TaxIdType.values().length);
        List<TaxIdDraft> eleven = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            eleven.add(new TaxIdDraft("TAX_ID", "ABC" + i));
        }
        assertBroken(draft(eleven, List.of()), "taxIds", LegalProfileConstants.TOO_MANY_TAX_IDS);
    }

    @Test
    void aTaxTypesCountryIsInformationalAndCanDifferFromTheRegistrationCountry() {
        assertThat(TaxIdType.PAN.country()).isEqualTo("IN");
        assertThat(TaxIdType.TRN.country()).isEqualTo("AE");
        assertThat(TaxIdType.TAX_ID.country()).isNull();
        LegalProfile p = LegalProfileRules.normalise(new LegalProfileDraft(null, null, null, null, "GB", null,
                List.of(new TaxIdDraft("PAN", "ABCDE1234F")), null, null));
        assertThat(p.taxIds()).hasSize(1);
    }

    private static String sample(TaxIdType type) {
        return switch (type) {
            case PAN -> "ABCDE1234F";
            case GSTIN -> "29ABCDE1234F1Z5";
            case TAN -> "ABCD12345E";
            case TRN -> "100123456789003";
            case VAT_SA -> "300000000000003";
            case VAT_GB -> "GB123456789";
            case CRN_GB -> "12345678";
            case EIN -> "12-3456789";
            case TAX_ID -> "XYZ123";
        };
    }

    @ParameterizedTest(name = "{0} {1} ok")
    @CsvSource(value = {
            "IN, 560001", "US, 94105", "US, 94105-1234", "SA, 12345", "SA, 12345-6789",
            "GB, SW1A 1AA", "GB, M1 1AE", "GB, ec1a1bb", "DE, 10115", "CA, K1A 0B1", "FR, NULL", "AE, NULL", "QA, NULL", "HK, NULL"
    }, nullValues = "NULL")
    void validPostalCodesPerCountry(String country, String postalCode) {
        LegalProfile p = LegalProfileRules.normalise(withAddress(address(country, "Region", postalCode)));
        assertThat(p.addresses().get(0).postalCode()).isEqualTo(postalCode == null ? null : postalCode.toUpperCase());
    }

    @ParameterizedTest(name = "{0} {1} refused")
    @CsvSource(value = {
            "IN, NULL", "IN, 060001", "IN, 56001", "US, NULL", "US, 9410", "US, 94105-12", "SA, NULL", "SA, 1234A",
            "GB, NULL", "GB, SW1A", "GB, 1AA SW1", "AE, 00000", "QA, 12345", "HK, 999077", "DE, -1234", "DE, A"
    }, nullValues = "NULL")
    void invalidPostalCodesPerCountry(String country, String postalCode) {
        assertBroken(withAddress(address(country, "Region", postalCode)), "addresses[0].postalCode", LegalProfileConstants.INVALID_POSTAL_CODE);
    }

    @Test
    void aPostalCodeLongerThanTwelveIsTooLong() {
        assertBroken(withAddress(address("DE", null, "1234567890123")), "addresses[0].postalCode", LegalProfileConstants.TOO_LONG);
    }

    @Test
    void anAddressNeedsLine1CityCountryAndForIndiaAndTheUsARegion() {
        assertBroken(withAddress(new AddressDraft("REGISTERED", " ", null, "City", "R", "560001", "IN")), "addresses[0].line1",
                LegalProfileConstants.ADDRESS_REQUIRED);
        assertBroken(withAddress(new AddressDraft("REGISTERED", "L1", null, null, "R", "560001", "IN")), "addresses[0].city",
                LegalProfileConstants.ADDRESS_REQUIRED);
        assertBroken(withAddress(new AddressDraft("REGISTERED", "L1", null, "City", "R", "560001", null)), "addresses[0].country",
                LegalProfileConstants.ADDRESS_REQUIRED);
        assertBroken(withAddress(address("IN", null, "560001")), "addresses[0].region", LegalProfileConstants.ADDRESS_REQUIRED);
        assertBroken(withAddress(address("US", " ", "94105")), "addresses[0].region", LegalProfileConstants.ADDRESS_REQUIRED);
        assertThat(LegalProfileRules.normalise(withAddress(address("GB", null, "SW1A 1AA"))).addresses().get(0).region()).isNull();
        assertBroken(withAddress(address("ZZ", "R", null)), "addresses[0].country", LegalProfileConstants.INVALID_COUNTRY);
    }

    @Test
    void addressTextLimitsAreEnforced() {
        assertBroken(withAddress(new AddressDraft("REGISTERED", "x".repeat(201), null, "City", null, null, "FR")), "addresses[0].line1",
                LegalProfileConstants.TOO_LONG);
        assertBroken(withAddress(new AddressDraft("REGISTERED", "L1", "x".repeat(201), "City", null, null, "FR")), "addresses[0].line2",
                LegalProfileConstants.TOO_LONG);
        assertBroken(withAddress(new AddressDraft("REGISTERED", "L1", null, "x".repeat(101), null, null, "FR")), "addresses[0].city",
                LegalProfileConstants.TOO_LONG);
        assertBroken(withAddress(new AddressDraft("REGISTERED", "L1", null, "City", "x".repeat(101), null, "FR")), "addresses[0].region",
                LegalProfileConstants.TOO_LONG);
        assertThat(LegalProfileRules.normalise(withAddress(new AddressDraft("REGISTERED", "x".repeat(200), "y".repeat(200),
                "c".repeat(100), "r".repeat(100), null, "FR"))).addresses()).hasSize(1);
    }

    @Test
    void addressKindsAreCheckedAndEachMayAppearOnce() {
        assertBroken(withAddress(new AddressDraft("BILLING", "L1", null, "City", null, null, "FR")), "addresses[0].kind",
                LegalProfileConstants.INVALID_ADDRESS_KIND);
        assertBroken(withAddress(new AddressDraft(null, "L1", null, "City", null, null, "FR")), "addresses[0].kind",
                LegalProfileConstants.INVALID_ADDRESS_KIND);
        assertBroken(draft(List.of(), Arrays.asList((AddressDraft) null)), "addresses[0].kind", LegalProfileConstants.INVALID_ADDRESS_KIND);
        AddressDraft registered = new AddressDraft("REGISTERED", "L1", null, "City", null, null, "FR");
        AddressDraft operating = new AddressDraft("operating", "L2", null, "City", null, null, "FR");
        assertBroken(draft(List.of(), List.of(registered, new AddressDraft("registered", "L3", null, "City", null, null, "FR"))),
                "addresses[1].kind", LegalProfileConstants.DUPLICATE_ADDRESS_KIND);
        assertThat(LegalProfileRules.normalise(draft(List.of(), List.of(registered, operating))).addresses()).hasSize(2);
        // A third address is always a duplicate kind: at most two.
        assertBroken(draft(List.of(), List.of(registered, operating, registered)), "addresses[2].kind",
                LegalProfileConstants.DUPLICATE_ADDRESS_KIND);
    }

    @Test
    void normalisationHelpers() {
        assertThat(LegalProfileRules.text(null)).isNull();
        assertThat(LegalProfileRules.text("  ")).isNull();
        assertThat(LegalProfileRules.text(" a b ")).isEqualTo("a b");
        assertThat(LegalProfileRules.code(" in ")).isEqualTo("IN");
        assertThat(LegalProfileRules.code(null)).isNull();
        assertThat(LegalProfileRules.taxValue(null)).isNull();
        assertThat(LegalProfileRules.taxValue(" \t ")).isNull();
        assertThat(LegalProfileRules.taxValue(" ab\tc d ")).isEqualTo("ABCD");
        assertThat(TaxIdType.PAN.accepts(null)).isFalse();
    }

    @Test
    void theEmptyProfileAndWithSaved() {
        LegalProfile empty = LegalProfile.empty();
        assertThat(empty.taxIds()).isEmpty();
        assertThat(empty.version()).isNull();
        LegalProfile saved = empty.withSaved(3, java.time.Instant.EPOCH, "u1");
        assertThat(saved.version()).isEqualTo(3L);
        assertThat(saved.updatedBy()).isEqualTo("u1");
        assertThat(new LegalProfile(null, null, null, null, null, false, null, null, null, null, null).addresses()).isEmpty();
    }
}
