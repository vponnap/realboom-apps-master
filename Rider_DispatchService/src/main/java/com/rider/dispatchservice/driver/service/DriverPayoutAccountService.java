package com.rider.dispatchservice.driver.service;

import com.rider.dispatchservice.driver.DriverValidationConstants;
import com.rider.dispatchservice.driver.dto.PayoutAccountRequest;
import com.rider.dispatchservice.driver.dto.PayoutAccountResponse;
import com.rider.dispatchservice.driver.model.DriverEntity;
import com.rider.dispatchservice.driver.model.DriverPayoutAccountEntity;
import com.rider.dispatchservice.driver.repository.DriverPayoutAccountRepository;
import com.rider.dispatchservice.driver.repository.DriverRepository;
import com.rider.dispatchservice.security.AuthPrincipal;
import com.rider.dispatchservice.shared.exception.BookingException;
import com.rider.dispatchservice.shared.exception.NotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * A driver's payout bank account. The caller must be signed in; a driver may reach only their own account, a staff or
 * service caller any driver's of an organization it may see. The full account number is stored but never returned; the
 * UPI id is returned as stored (it is meant to be shared) and never logged.
 */
@Service
@RequiredArgsConstructor
public class DriverPayoutAccountService {

    private final DriverPayoutAccountRepository payoutAccountRepository;
    private final DriverRepository driverRepository;
    private final Clock clock;

    /** The driver's account (masked), or null when none is on file. */
    @Transactional(readOnly = true)
    public PayoutAccountResponse get(AuthPrincipal caller, String driverId) {
        assertMayAccess(caller, driverId);
        visibleDriver(driverId);
        return payoutAccountRepository.findByDriverId(driverId).map(AccountNumberMasker::toResponse).orElse(null);
    }

    /** Creates or replaces the driver's account and returns it masked. */
    @Transactional
    public PayoutAccountResponse upsert(AuthPrincipal caller, String driverId, PayoutAccountRequest request) {
        assertMayAccess(caller, driverId);
        DriverEntity driver = visibleDriver(driverId);
        return AccountNumberMasker.toResponse(save(driver, request));
    }

    /** Stores the account given at registration; joins the driver's create transaction. */
    @Transactional
    public void saveForNewDriver(DriverEntity driver, PayoutAccountRequest request) {
        save(driver, request);
    }

    private DriverPayoutAccountEntity save(DriverEntity driver, PayoutAccountRequest request) {
        LocalDateTime now = LocalDateTime.now(clock);
        DriverPayoutAccountEntity account = payoutAccountRepository.findByDriverId(driver.getId())
                .orElseGet(() -> {
                    DriverPayoutAccountEntity created = new DriverPayoutAccountEntity();
                    created.setDriverId(driver.getId());
                    created.setCreatedAt(now);
                    return created;
                });
        // The account belongs to the driver's organization, whoever (a service without one, say) writes it.
        account.setTenantId(driver.getTenantId());
        account.setAccountHolderName(request.getAccountHolderName());
        if (request.getAccountNumber() != null) {
            account.setAccountNumber(request.getAccountNumber());
        } else if (account.getAccountNumber() == null) {
            throw new BookingException(DriverValidationConstants.ACCOUNT_NUMBER_REQUIRED_MESSAGE);
        }
        account.setIfscCode(request.getIfscCode());
        account.setBankName(request.getBankName());
        if (request.upiIdProvided()) {
            account.setUpiId(request.getUpiId());
        }
        account.setUpdatedAt(now);
        return payoutAccountRepository.save(account);
    }

    /**
     * The driver's own UPI id for a backend service acting in {@code tenantId} (Rider_RideService, so the ride's customer can pay the
     * driver directly); null when the driver has none. A driver of another organization is not found.
     *
     * @throws BookingException  (400) when no organization is named
     * @throws NotFoundException (404) when the driver is unknown or belongs to another organization
     */
    @Transactional(readOnly = true)
    public String upiIdInOrganization(String driverId, String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new BookingException(DriverValidationConstants.UPI_ID_TENANT_REQUIRED_MESSAGE);
        }
        DriverEntity driver = visibleDriver(driverId);
        if (!tenantId.trim().equals(driver.getTenantId())) {
            throw new NotFoundException(DriverValidationConstants.DRIVER_NOT_FOUND_MESSAGE_PREFIX + driverId);
        }
        return payoutAccountRepository.findByDriverId(driverId).map(DriverPayoutAccountEntity::getUpiId).orElse(null);
    }

    private static void assertMayAccess(AuthPrincipal caller, String driverId) {
        if (caller == null) {
            throw new AuthenticationCredentialsNotFoundException(
                    DriverValidationConstants.PAYOUT_ACCOUNT_AUTH_REQUIRED_MESSAGE);
        }
        if (caller.isDriver() && !driverId.equals(caller.userId())) {
            throw new AccessDeniedException(DriverValidationConstants.PAYOUT_ACCOUNT_FORBIDDEN_MESSAGE);
        }
    }

    private DriverEntity visibleDriver(String driverId) {
        return driverRepository.findById(driverId).orElseThrow(
                () -> new NotFoundException(DriverValidationConstants.DRIVER_NOT_FOUND_MESSAGE_PREFIX + driverId));
    }
}
