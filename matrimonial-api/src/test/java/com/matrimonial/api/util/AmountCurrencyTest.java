package com.matrimonial.api.util;

import com.matrimonial.api.config.MoneyProperties;
import com.matrimonial.api.domain.Preference;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.repository.document.PreferenceDocument;
import com.matrimonial.api.repository.document.ProfileDocument;
import com.matrimonial.api.repository.mapper.PreferenceMapper;
import com.matrimonial.api.repository.mapper.ProfileMapper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Incomes carry their currency in storage: a written income takes the given currency, an unset one has none, an income read
 * from a document written before currencies existed is INR, and the storage padding of numeric(19,4) never reaches the API.
 */
class AmountCurrencyTest {

    @Test
    void aCurrencyTravelsOnlyWithASetAmount() {
        assertThat(AmountCurrency.of(null, "INR")).isNull();
        assertThat(AmountCurrency.of(BigDecimal.TEN, "AED")).isEqualTo("AED");
        assertThat(AmountCurrency.stored(null, BigDecimal.TEN)).isEqualTo(MoneyConstants.DEFAULT_CURRENCY);
        assertThat(AmountCurrency.stored("USD", BigDecimal.TEN)).isEqualTo("USD");
        assertThat(AmountCurrency.stored("USD", null)).isNull();
    }

    @Test
    void readBackAmountsLoseOnlyTheStoragePadding() {
        assertThat(AmountCurrency.plain(new BigDecimal("500000.0000"))).isEqualTo(new BigDecimal("500000"));
        assertThat(AmountCurrency.plain(new BigDecimal("12.5000"))).isEqualTo(new BigDecimal("12.5"));
        assertThat(AmountCurrency.plain(new BigDecimal("500000.0000")).toString()).isEqualTo("500000");
        assertThat(AmountCurrency.plain(null)).isNull();
    }

    @Test
    void theDeploymentCurrencyDefaultsToInr() {
        assertThat(new MoneyProperties().getCurrency()).isEqualTo("INR");
    }

    @Test
    void theMongoMappersKeepTheIncomeCurrencyAndReadOldDocumentsAsInr() {
        ProfileMapper profiles = new ProfileMapper();
        Profile profile = Profile.builder().annualIncome(new BigDecimal("1200000")).annualIncomeCurrency("AED").build();
        ProfileDocument written = profiles.toDocument(profile);
        assertThat(written.getAnnualIncome()).isEqualByComparingTo("1200000");
        assertThat(written.getAnnualIncomeCurrency()).isEqualTo("AED");

        ProfileDocument old = ProfileDocument.builder().annualIncome(new BigDecimal("900000")).build();
        Profile read = profiles.toDomain(old);
        assertThat(read.getAnnualIncome()).isEqualTo(new BigDecimal("900000"));
        assertThat(read.getAnnualIncomeCurrency()).isEqualTo("INR");
        assertThat(profiles.toDomain(ProfileDocument.builder().build()).getAnnualIncomeCurrency()).isNull();

        PreferenceMapper preferences = new PreferenceMapper();
        Preference preference = Preference.builder().minAnnualIncome(new BigDecimal("300000")).build();
        PreferenceDocument prefDoc = preferences.toDocument(preference);
        assertThat(prefDoc.getMinAnnualIncomeCurrency()).isNull(); // no currency given: the service always sets one
        prefDoc.setMaxAnnualIncome(new BigDecimal("800000.0000"));
        Preference readPref = preferences.toDomain(prefDoc);
        assertThat(readPref.getMinAnnualIncomeCurrency()).isEqualTo("INR");
        assertThat(readPref.getMaxAnnualIncome()).isEqualTo(new BigDecimal("800000"));
        assertThat(readPref.getMaxAnnualIncomeCurrency()).isEqualTo("INR");
    }
}
