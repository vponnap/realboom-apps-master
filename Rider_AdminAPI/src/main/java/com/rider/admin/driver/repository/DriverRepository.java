package com.rider.admin.driver.repository;

import com.rider.admin.driver.model.Driver;
import com.rider.admin.shared.enums.DriverStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.railcab.phone.PhoneNumbers;

import java.util.List;
import java.util.Optional;

/** Persistence port for drivers. Database-agnostic; see {@code document.DocumentDriverRepository}. */
public interface DriverRepository {

    Driver save(Driver driver);

    Optional<Driver> findById(String id);

    Driver findByIdOrThrow(String id);

    Optional<Driver> findByPhoneNumber(String phoneNumber);

    /**
     * Finds a driver by phone whichever way the row was written: E.164, digits with the country code, or the bare national
     * number older rows hold. A text that is not a valid phone number falls back to an exact match.
     */
    default Optional<Driver> findByAnyPhoneForm(String phone) {
        if (phone == null || phone.isBlank()) {
            return Optional.empty();
        }
        List<String> variants = storedForms(phone);
        if (variants.isEmpty()) {
            return findByPhoneNumber(phone);
        }
        for (String variant : variants) {
            Optional<Driver> found = findByPhoneNumber(variant);
            if (found.isPresent()) {
                return found;
            }
        }
        return Optional.empty();
    }

    Page<Driver> findPendingDrivers(String vendorId, Pageable pageable);

    Page<Driver> findAll(String search, DriverStatus status, String vendorId, Pageable pageable);

    /**
     * The written forms a stored row may hold for this number. The bare national number is only a candidate for numbers of
     * the default region: for any other country it could collide with an unrelated number of the default region.
     */
    private static List<String> storedForms(String phone) {
        return PhoneNumbers.parse(phone).map(p -> {
            List<String> forms = new java.util.ArrayList<>(List.of(p.e164(), p.e164().substring(1)));
            if (p.region().equals(PhoneNumbers.defaultRegion())) {
                forms.add(p.nationalNumber());
            }
            return forms;
        }).orElse(List.of());
    }
}
