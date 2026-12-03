package com.railcab.wallet.application.view;

import java.util.List;

/** Alerts with how many are still open. */
public record AlertList(long open, List<AlertView> alerts) {
}
