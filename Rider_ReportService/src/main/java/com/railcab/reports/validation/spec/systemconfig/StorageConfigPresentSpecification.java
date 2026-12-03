package com.railcab.reports.validation.spec.systemconfig;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.storage.file.model.FileStorageInfo;
import com.railcab.reports.validation.spec.ValidationFailure;
import com.railcab.reports.validation.spec.ValidationSpecification;

import java.util.Optional;

public class StorageConfigPresentSpecification implements ValidationSpecification<FileStorageInfo> {

    @Override
    public Optional<ValidationFailure> validate(FileStorageInfo candidate) {
        if (candidate == null) {
            return Optional.of(new ValidationFailure(ReportsConstants.ERR_REQUEST_OBJECT_NULL, "INVALID_STORAGE_CONFIG"));
        }
        if (candidate.getProvider() == null) {
            return Optional.of(new ValidationFailure(ReportsConstants.ERR_UNSUPPORTED_STORAGE_PROVIDER + "null",
                    "INVALID_STORAGE_CONFIG"));
        }
        return Optional.empty();
    }
}
