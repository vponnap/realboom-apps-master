package com.railcab.train.config;

import com.railcab.train.common.money.MoneyConstants;
import com.railcab.train.common.money.MoneyDefaults;
import org.springframework.beans.factory.InitializingBean;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * The currency this deployment records an amount in when nothing else names one ({@code railcab.train.currency}, an ISO
 * 4217 code). Every stored amount carries its own currency column (V9); this is the value written there for new amounts,
 * the currency of computed amounts the API returns, and the currency a legacy bare-number amount on the wire is read in
 * (published to {@link MoneyDefaults} at startup).
 */
@Component
@Validated
@ConfigurationProperties(prefix = "railcab.train")
public class TrainMoneyProperties implements InitializingBean {

    @Pattern(regexp = MoneyConstants.CURRENCY_CODE_PATTERN)
    private String currency = MoneyConstants.DEFAULT_CURRENCY;

    /** @return the currency for new amounts */
    public String getCurrency() {
        return currency;
    }

    /** @param currency the currency for new amounts (ISO 4217) */
    public void setCurrency(String currency) {
        this.currency = currency;
    }

    @Override
    public void afterPropertiesSet() {
        MoneyDefaults.useCurrency(currency);
    }
}
