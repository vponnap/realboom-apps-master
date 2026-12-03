package com.railcab.franchise.application;

import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.FranchiseConstants;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.driver.AddedDriver;
import com.railcab.franchise.domain.driver.DriverFranchise;
import com.railcab.franchise.domain.driver.DriverFranchiseOption;
import com.railcab.franchise.domain.driver.DriverMember;
import com.railcab.franchise.domain.driver.DriverMembershipStore;
import com.railcab.franchise.domain.driver.NewDriver;

/**
 * Drivers and their franchise. A franchise takes drivers when it is ACTIVE and has the driver application
 * ({@link FranchiseConstants#DRIVER_APPLICATION_CODE}); drivers never touch its agent limit. A missing franchise and one owned by
 * someone else are answered alike on the owner's list.
 */
@Service
public class DriverMembershipService implements DriverMembershipUseCase {

    private static final Logger log = LoggerFactory.getLogger(DriverMembershipService.class);

    private final FranchiseStore franchises;
    private final DriverMembershipStore drivers;

    public DriverMembershipService(FranchiseStore franchises, DriverMembershipStore drivers) {
        this.franchises = franchises;
        this.drivers = drivers;
    }

    @Override
    public List<DriverFranchiseOption> franchiseOptions(String tenantId) {
        return drivers.franchiseOptions(requireTenant(tenantId), FranchiseConstants.DRIVER_APPLICATION_CODE,
                FranchiseConstants.MAX_DRIVER_FRANCHISE_OPTIONS);
    }

    @Override
    public Optional<DriverFranchiseRef> driverFranchise(String tenantId, String franchiseId) {
        String tenant = requireTenant(tenantId);
        if (DriverText.blank(franchiseId)) {
            return Optional.empty();
        }
        return franchises.find(tenant, franchiseId.trim())
                .filter(DriverMembershipService::takesDrivers)
                .map(f -> new DriverFranchiseRef(f.unitId(), f.code(), f.code(), f.ownerUserId()));
    }

    @Override
    public AddedDriver addDriver(String tenantId, AddDriverCommand command) {
        String tenant = requireTenant(tenantId);
        if (command == null || DriverText.blank(command.userId()) || DriverText.blank(command.franchiseId())
                || DriverText.blank(command.name())) {
            throw FranchiseException.invalid("The driver, the franchise and the driver's name are required");
        }
        String franchiseId = command.franchiseId().trim();
        FranchiseView franchise = franchises.find(tenant, franchiseId)
                .orElseThrow(() -> FranchiseException.notFound("Franchise not found: " + franchiseId));
        if (!takesDrivers(franchise)) {
            throw FranchiseException.invalid("The franchise " + franchise.code() + " does not take drivers ("
                    + FranchiseConstants.DRIVER_APPLICATION_CODE + ")");
        }
        NewDriver driver = new NewDriver(command.userId().trim(), franchise.unitId(),
                DriverText.capped(command.name(), FranchiseConstants.MAX_MEMBER_NAME_LENGTH),
                DriverText.capped(command.phone(), FranchiseConstants.MAX_MEMBER_PHONE_LENGTH),
                DriverText.capped(command.email(), FranchiseConstants.MAX_MEMBER_EMAIL_LENGTH));
        return drivers.addDriver(tenant, driver);
    }

    @Override
    public AddedDriver linkDriverAsAdmin(String tenantId, String actorUserId, AddDriverCommand command) {
        if (command == null) {
            throw FranchiseException.invalid("The driver, the franchise and the driver's name are required");
        }
        String name = DriverText.blank(command.name()) ? command.userId() : command.name();
        AddedDriver added = addDriver(tenantId, new AddDriverCommand(command.userId(), command.franchiseId(), name, command.phone(),
                command.email()));
        if (added.created()) {
            log.info("Driver {} linked to franchise {} by {}", added.userId(), added.franchiseId(), actorUserId);
        }
        return added;
    }

    @Override
    public void unlinkDriverAsAdmin(String tenantId, String actorUserId, String franchiseId, String userId) {
        String tenant = requireTenant(tenantId);
        FranchiseView franchise = franchises.findAnyStatus(tenant, franchiseId)
                .orElseThrow(() -> FranchiseException.notFound("Franchise not found: " + franchiseId));
        if (DriverText.blank(userId) || !drivers.removeDriver(tenant, franchise.unitId(), userId.trim())) {
            throw FranchiseException.notFound("Driver not found in franchise " + franchise.code() + ": " + userId);
        }
        log.info("Driver {} unlinked from franchise {} by {}", userId.trim(), franchise.code(), actorUserId);
    }

    @Override
    public Optional<DriverFranchise> franchiseOfDriver(String tenantId, String userId) {
        String tenant = requireTenant(tenantId);
        if (DriverText.blank(userId)) {
            return Optional.empty();
        }
        return drivers.activeFranchiseOfDriver(tenant, userId.trim());
    }

    @Override
    public Paging.Result<DriverMember> driversOfOwnFranchise(String tenantId, String callerUserId, String franchiseId, Paging.Query page) {
        String tenant = requireTenant(tenantId);
        FranchiseView franchise = franchises.find(tenant, franchiseId)
                .filter(f -> callerUserId != null && callerUserId.equals(f.ownerUserId()))
                .orElseThrow(() -> FranchiseException.notFound("Franchise not found: " + franchiseId));
        return drivers.drivers(tenant, franchise.unitId(), page);
    }

    @Override
    public Paging.Result<DriverMember> driversAsAdmin(String tenantId, String franchiseId, Paging.Query page) {
        String tenant = requireTenant(tenantId);
        FranchiseView franchise = franchises.findAnyStatus(tenant, franchiseId)
                .orElseThrow(() -> FranchiseException.notFound("Franchise not found: " + franchiseId));
        return drivers.drivers(tenant, franchise.unitId(), page);
    }

    private static boolean takesDrivers(FranchiseView franchise) {
        return franchise.application(FranchiseConstants.DRIVER_APPLICATION_CODE).isPresent();
    }

    private static String requireTenant(String tenantId) {
        if (DriverText.blank(tenantId)) {
            throw FranchiseException.invalid("Organization is required");
        }
        return tenantId.trim();
    }
}
