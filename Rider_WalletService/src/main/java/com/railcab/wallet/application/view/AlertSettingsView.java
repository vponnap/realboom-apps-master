package com.railcab.wallet.application.view;

import com.railcab.wallet.common.money.MoneyAmount;
import java.util.List;

/** An organization's alert settings as the screen shows them. Amounts are plain decimals, null = off. */
public record AlertSettingsView(boolean enabled, List<String> recipients, MoneyAmount lowFloatThreshold, MoneyAmount largeTransferThreshold) {
}
