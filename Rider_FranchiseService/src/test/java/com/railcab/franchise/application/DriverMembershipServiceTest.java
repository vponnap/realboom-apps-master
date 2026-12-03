package com.railcab.franchise.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.railcab.franchise.application.DriverMembershipUseCase.AddDriverCommand;
import com.railcab.franchise.application.DriverMembershipUseCase.DriverFranchiseRef;
import com.railcab.franchise.domain.FranchiseConstants;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.ApplicationView;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.driver.AddedDriver;
import com.railcab.franchise.domain.driver.DriverFranchise;
import com.railcab.franchise.domain.driver.DriverFranchiseOption;
import com.railcab.franchise.domain.driver.DriverMember;
import com.railcab.franchise.domain.driver.DriverMembershipStore;
import com.railcab.franchise.domain.driver.NewDriver;

/** The driver membership rules: which franchise takes drivers, what is stored, who may list a franchise's drivers. */
class DriverMembershipServiceTest {

    private static final String T = "org-a";
    private static final Paging.Query PAGE = new Paging.Query(0, 20);

    private final FranchiseStore franchises = mock(FranchiseStore.class);
    private final DriverMembershipStore store = mock(DriverMembershipStore.class);
    private final DriverMembershipService service = new DriverMembershipService(franchises, store);

    private static FranchiseView franchise(String id, String owner, String... applications) {
        List<ApplicationView> apps = java.util.Arrays.stream(applications)
                .map(a -> new ApplicationView(a, 5, 0, BigDecimal.ONE, "INR", null, null)).toList();
        return FranchiseView.of(id, "RBM-" + id, "RBM-" + id, owner, FranchiseConstants.STATUS_ACTIVE, apps);
    }

    private static Paging.Result<DriverMember> page() {
        return new Paging.Result<>(List.of(new DriverMember("m1", "f1", "d1", "Ravi", null, null, Instant.EPOCH)), 0, 20, 1);
    }

    @Test
    void franchiseOptionsAreTheDriverApplicationsCapped() {
        List<DriverFranchiseOption> options = List.of(new DriverFranchiseOption("f1", "RBM-f1", "c", "City"));
        when(store.franchiseOptions(T, FranchiseConstants.DRIVER_APPLICATION_CODE, FranchiseConstants.MAX_DRIVER_FRANCHISE_OPTIONS))
                .thenReturn(options);

        assertThat(service.franchiseOptions(" org-a ")).isEqualTo(options);
    }

    @Test
    void theOrganizationIsAlwaysRequired() {
        assertThatThrownBy(() -> service.franchiseOptions(" ")).isInstanceOf(FranchiseException.class)
                .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.INVALID);
        assertThatThrownBy(() -> service.driverFranchise(null, "f1")).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> service.franchiseOfDriver("", "d1")).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> service.addDriver(null, new AddDriverCommand("d1", "f1", "Ravi", null, null)))
                .isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> service.driversAsAdmin(null, "f1", PAGE)).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> service.driversOfOwnFranchise(null, "o", "f1", PAGE)).isInstanceOf(FranchiseException.class);
        verifyNoInteractions(store, franchises);
    }

    @Test
    void aFranchiseTakesDriversOnlyWhenActiveWithTheDriverApplication() {
        when(franchises.find(T, "f1")).thenReturn(Optional.of(franchise("f1", "owner-1", "bestride_rider_app")));
        when(franchises.find(T, "f2")).thenReturn(Optional.of(franchise("f2", "owner-2", "MATRIMONY")));
        when(franchises.find(T, "f3")).thenReturn(Optional.empty());

        assertThat(service.driverFranchise(T, " f1 ")).contains(new DriverFranchiseRef("f1", "RBM-f1", "RBM-f1", "owner-1"));
        assertThat(service.driverFranchise(T, "f2")).isEmpty();
        assertThat(service.driverFranchise(T, "f3")).isEmpty();
        assertThat(service.driverFranchise(T, " ")).isEmpty();
    }

    @Test
    void addingADriverStoresTidiedTextInTheCheckedFranchise() {
        when(franchises.find(T, "f1")).thenReturn(Optional.of(franchise("f1", "owner-1", FranchiseConstants.DRIVER_APPLICATION_CODE)));
        AddedDriver added = new AddedDriver("m1", "f1", "d1", true);
        when(store.addDriver(T, new NewDriver("d1", "f1", "Ravi", "+919000000001", null))).thenReturn(added);

        assertThat(service.addDriver(T, new AddDriverCommand(" d1 ", " f1 ", " Ravi ", " +919000000001 ", "  "))).isEqualTo(added);
    }

    @Test
    void anOverlongNameIsCutToTheColumn() {
        when(franchises.find(T, "f1")).thenReturn(Optional.of(franchise("f1", "owner-1", FranchiseConstants.DRIVER_APPLICATION_CODE)));
        String longName = "x".repeat(FranchiseConstants.MAX_MEMBER_NAME_LENGTH + 5);
        String cut = "x".repeat(FranchiseConstants.MAX_MEMBER_NAME_LENGTH);
        when(store.addDriver(T, new NewDriver("d1", "f1", cut, null, "a@b.co"))).thenReturn(new AddedDriver("m1", "f1", "d1", false));

        assertThat(service.addDriver(T, new AddDriverCommand("d1", "f1", longName, null, "a@b.co")).created()).isFalse();
    }

    @Test
    void addingNeedsTheDriverTheFranchiseAndAName() {
        assertThatThrownBy(() -> service.addDriver(T, null)).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> service.addDriver(T, new AddDriverCommand(null, "f1", "Ravi", null, null))).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> service.addDriver(T, new AddDriverCommand("d1", " ", "Ravi", null, null))).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> service.addDriver(T, new AddDriverCommand("d1", "f1", "", null, null)))
                .isInstanceOf(FranchiseException.class)
                .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.INVALID);
        verify(store, never()).addDriver(anyString(), any());
    }

    @Test
    void anUnknownOrInactiveFranchiseIsNotFoundAndOneWithoutTheDriverApplicationIsInvalid() {
        when(franchises.find(T, "f9")).thenReturn(Optional.empty());
        when(franchises.find(T, "f2")).thenReturn(Optional.of(franchise("f2", "owner-2", "MATRIMONY")));

        assertThatThrownBy(() -> service.addDriver(T, new AddDriverCommand("d1", "f9", "Ravi", null, null)))
                .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.NOT_FOUND);
        assertThatThrownBy(() -> service.addDriver(T, new AddDriverCommand("d1", "f2", "Ravi", null, null)))
                .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.INVALID);
        verify(store, never()).addDriver(anyString(), any());
    }

    @Test
    void theFranchiseOfADriverComesFromTheStore() {
        DriverFranchise f = new DriverFranchise("f1", "RBM-f1", Instant.EPOCH);
        when(store.activeFranchiseOfDriver(T, "d1")).thenReturn(Optional.of(f));

        assertThat(service.franchiseOfDriver(T, " d1 ")).contains(f);
        assertThat(service.franchiseOfDriver(T, null)).isEmpty();
    }

    @Test
    void onlyTheOwnerOfAnActiveFranchiseListsItsDrivers() {
        when(franchises.find(T, "f1")).thenReturn(Optional.of(franchise("f1", "owner-1", FranchiseConstants.DRIVER_APPLICATION_CODE)));
        when(franchises.find(T, "f9")).thenReturn(Optional.empty());
        when(store.drivers(T, "f1", PAGE)).thenReturn(page());

        assertThat(service.driversOfOwnFranchise(T, "owner-1", "f1", PAGE).totalElements()).isEqualTo(1);
        assertThatThrownBy(() -> service.driversOfOwnFranchise(T, "someone-else", "f1", PAGE))
                .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.NOT_FOUND);
        assertThatThrownBy(() -> service.driversOfOwnFranchise(T, null, "f1", PAGE)).isInstanceOf(FranchiseException.class);
        assertThatThrownBy(() -> service.driversOfOwnFranchise(T, "owner-1", "f9", PAGE)).isInstanceOf(FranchiseException.class);
    }

    @Test
    void theAdministratorListsAnyFranchiseWhateverItsStatus() {
        when(franchises.findAnyStatus(T, "f1")).thenReturn(Optional.of(franchise("f1", "owner-1")));
        when(franchises.findAnyStatus(T, "f9")).thenReturn(Optional.empty());
        when(store.drivers(T, "f1", PAGE)).thenReturn(page());

        assertThat(service.driversAsAdmin(T, "f1", PAGE).items()).extracting(DriverMember::name).containsExactly("Ravi");
        assertThatThrownBy(() -> service.driversAsAdmin(T, "f9", PAGE))
                .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.NOT_FOUND);
    }

    @Test
    void anAdministratorLinksAnExistingDriverWithTheUserIdAsNameWhenNoneIsGiven() {
        when(franchises.find(T, "f1")).thenReturn(Optional.of(franchise("f1", "owner-1", FranchiseConstants.DRIVER_APPLICATION_CODE)));
        AddedDriver added = new AddedDriver("m1", "f1", "d1", true);
        when(store.addDriver(T, new NewDriver("d1", "f1", "d1", null, null))).thenReturn(added);
        when(store.addDriver(T, new NewDriver("d1", "f1", "Ravi", null, null))).thenReturn(new AddedDriver("m1", "f1", "d1", false));

        assertThat(service.linkDriverAsAdmin(T, "admin-1", new AddDriverCommand("d1", "f1", null, null, null))).isEqualTo(added);
        assertThat(service.linkDriverAsAdmin(T, "admin-1", new AddDriverCommand("d1", "f1", "Ravi", null, null)).created()).isFalse();
        assertThatThrownBy(() -> service.linkDriverAsAdmin(T, "admin-1", null)).isInstanceOf(FranchiseException.class);
    }

    @Test
    void linkingIntoAFranchiseOfAnotherOrganizationIsNotFound() {
        // the franchise exists in org-a only: org-b's administrator cannot see it, so nothing is stored
        when(franchises.find("org-b", "f1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.linkDriverAsAdmin("org-b", "admin-b", new AddDriverCommand("d1", "f1", "Ravi", null, null)))
                .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.NOT_FOUND);
        verify(store, never()).addDriver(anyString(), any());
    }

    @Test
    void anAdministratorUnlinksAnActiveDriverOfAFranchiseOfTheOrganization() {
        when(franchises.findAnyStatus(T, "f1")).thenReturn(Optional.of(franchise("f1", "owner-1")));
        when(franchises.findAnyStatus("org-b", "f1")).thenReturn(Optional.empty());
        when(store.removeDriver(T, "f1", "d1")).thenReturn(true);

        service.unlinkDriverAsAdmin(T, "admin-1", "f1", " d1 ");

        verify(store).removeDriver(T, "f1", "d1");
        assertThatThrownBy(() -> service.unlinkDriverAsAdmin(T, "admin-1", "f1", "d2"))
                .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.NOT_FOUND);
        assertThatThrownBy(() -> service.unlinkDriverAsAdmin(T, "admin-1", "f1", " "))
                .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.NOT_FOUND);
        assertThatThrownBy(() -> service.unlinkDriverAsAdmin("org-b", "admin-b", "f1", "d1"))
                .extracting(e -> ((FranchiseException) e).kind()).isEqualTo(FranchiseException.Kind.NOT_FOUND);
        verify(store, never()).removeDriver(eq("org-b"), anyString(), anyString());
    }
}
