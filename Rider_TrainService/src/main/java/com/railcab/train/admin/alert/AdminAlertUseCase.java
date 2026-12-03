package com.railcab.train.admin.alert;

import com.railcab.train.admin.alert.dto.TrainAlertItem;

import java.util.List;

/** Admin feed of things that need an operator's attention. */
public interface AdminAlertUseCase {

    /**
     * Composes the current alerts from reconciliation and refund state: critical first, then newest first.
     *
     * @return up to 200 alerts, empty when nothing needs attention
     */
    List<TrainAlertItem> alerts();
}
