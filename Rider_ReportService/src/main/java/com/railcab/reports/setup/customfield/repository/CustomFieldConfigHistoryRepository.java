package com.railcab.reports.setup.customfield.repository;

import com.railcab.reports.setup.customfield.model.CustomFieldConfigHistory;

public interface CustomFieldConfigHistoryRepository {

    CustomFieldConfigHistory save(CustomFieldConfigHistory history);
}
