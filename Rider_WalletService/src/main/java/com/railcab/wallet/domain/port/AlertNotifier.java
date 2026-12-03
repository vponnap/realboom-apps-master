package com.railcab.wallet.domain.port;

import com.railcab.wallet.domain.model.Alert;

import java.util.List;

/** Tells people about an alert through the notification service. */
public interface AlertNotifier {

    /** Hands the alert to the notification service. Throws when it could not be handed over (the alert stays un-notified). */
    void notify(Alert alert, List<String> recipients);
}
