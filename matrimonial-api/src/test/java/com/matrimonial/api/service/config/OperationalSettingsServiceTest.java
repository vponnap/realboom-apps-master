package com.matrimonial.api.service.config;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.OperationalSettings;
import com.matrimonial.api.dto.AccountLimitsRequest;
import com.matrimonial.api.dto.BoostSettingsRequest;
import com.matrimonial.api.dto.InterestSettingsRequest;
import com.matrimonial.api.dto.MatchingWeightsRequest;
import com.matrimonial.api.dto.OperationalSettingsResponse;
import com.matrimonial.api.dto.PaymentGatewaySettingsRequest;
import com.matrimonial.api.dto.RateLimitSettingsRequest;
import com.matrimonial.api.exception.InvalidMatchingWeightsException;
import com.matrimonial.api.repository.OperationalSettingsRepository;
import com.matrimonial.api.service.ratelimit.RateLimiterService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OperationalSettingsServiceTest {

    @Mock
    private OperationalSettingsRepository operationalSettingsRepository;

    @Mock
    private RateLimiterService rateLimiterService;

    private OperationalSettingsService operationalSettingsService;

    @BeforeEach
    void setUp() {
        operationalSettingsService = new OperationalSettingsService(operationalSettingsRepository, rateLimiterService);
    }

    @Test
    void getSettingsReturnsDefaultsWhenNoneStoredYetWithoutPersistingThem() {
        when(operationalSettingsRepository.findById(OperationalSettingsService.SINGLETON_ID)).thenReturn(Optional.empty());

        OperationalSettingsResponse response = operationalSettingsService.getSettings();

        assertThat(response.getMatchWeightAge()).isEqualTo(0.25);
        assertThat(response.getMatchTopN()).isEqualTo(10);
        assertThat(response.getInterestFreeDailyLimit()).isEqualTo(5);
        assertThat(response.getBoostDurationHours()).isEqualTo(24);
        assertThat(response.getRateLimitLoginIpCapacity()).isEqualTo(10);
        assertThat(response.getActivePaymentGatewayProvider()).isEqualTo(DomainEnums.PaymentGatewayType.DEV_LOGGING);
        assertThat(response.getMaxPhotosPerProfile()).isEqualTo(6);
        verify(operationalSettingsRepository, never()).save(any());
    }

    @Test
    void weightAgeReturnsStoredValueWithoutPersistingADefault() {
        OperationalSettings stored = OperationalSettings.builder().id(OperationalSettingsService.SINGLETON_ID)
                .matchWeightAge(0.4).build();
        when(operationalSettingsRepository.findById(OperationalSettingsService.SINGLETON_ID)).thenReturn(Optional.of(stored));

        assertThat(operationalSettingsService.weightAge()).isEqualTo(0.4);
        verify(operationalSettingsRepository, never()).save(any());
    }

    @Test
    void updateMatchingWeightsRejectsWeightsNotSummingToOne() {
        MatchingWeightsRequest request = new MatchingWeightsRequest();
        request.setWeightAge(0.5);
        request.setWeightLocation(0.5);
        request.setWeightCommunity(0.5);
        request.setWeightEducationProfession(0.0);
        request.setWeightHeight(0.0);
        request.setWeightMaritalStatus(0.0);
        request.setWeightIncome(0.0);
        request.setTopN(10);
        request.setCandidatePoolSize(200);

        assertThatThrownBy(() -> operationalSettingsService.updateMatchingWeights(request, "ops-1"))
                .isInstanceOf(InvalidMatchingWeightsException.class);

        verify(operationalSettingsRepository, never()).save(any());
    }

    @Test
    void updateMatchingWeightsSavesWhenWeightsSumToOne() {
        when(operationalSettingsRepository.findById(OperationalSettingsService.SINGLETON_ID)).thenReturn(Optional.empty());
        when(operationalSettingsRepository.save(any(OperationalSettings.class))).thenAnswer(inv -> inv.getArgument(0));

        MatchingWeightsRequest request = new MatchingWeightsRequest();
        request.setWeightAge(0.3);
        request.setWeightLocation(0.2);
        request.setWeightCommunity(0.2);
        request.setWeightEducationProfession(0.15);
        request.setWeightHeight(0.1);
        request.setWeightMaritalStatus(0.03);
        request.setWeightIncome(0.02);
        request.setTopN(15);
        request.setCandidatePoolSize(300);

        OperationalSettingsResponse response = operationalSettingsService.updateMatchingWeights(request, "ops-1");

        assertThat(response.getMatchWeightAge()).isEqualTo(0.3);
        assertThat(response.getMatchTopN()).isEqualTo(15);
        assertThat(response.getUpdatedByUserId()).isEqualTo("ops-1");

        ArgumentCaptor<OperationalSettings> captor = ArgumentCaptor.forClass(OperationalSettings.class);
        verify(operationalSettingsRepository).save(captor.capture());
        assertThat(captor.getValue().getUpdatedAt()).isNotNull();
    }

    @Test
    void updateInterestSettingsPersistsBothFields() {
        when(operationalSettingsRepository.findById(OperationalSettingsService.SINGLETON_ID)).thenReturn(Optional.empty());
        when(operationalSettingsRepository.save(any(OperationalSettings.class))).thenAnswer(inv -> inv.getArgument(0));

        InterestSettingsRequest request = new InterestSettingsRequest();
        request.setResendCooldownDays(30);
        request.setFreeDailyLimit(10);

        OperationalSettingsResponse response = operationalSettingsService.updateInterestSettings(request, "ops-1");

        assertThat(response.getInterestResendCooldownDays()).isEqualTo(30);
        assertThat(response.getInterestFreeDailyLimit()).isEqualTo(10);
    }

    @Test
    void updateBoostSettingsPersistsDuration() {
        when(operationalSettingsRepository.findById(OperationalSettingsService.SINGLETON_ID)).thenReturn(Optional.empty());
        when(operationalSettingsRepository.save(any(OperationalSettings.class))).thenAnswer(inv -> inv.getArgument(0));

        BoostSettingsRequest request = new BoostSettingsRequest();
        request.setDurationHours(48);

        OperationalSettingsResponse response = operationalSettingsService.updateBoostSettings(request, "ops-1");

        assertThat(response.getBoostDurationHours()).isEqualTo(48);
    }

    @Test
    void updateRateLimitSettingsPersistsAndClearsRateLimiterBuckets() {
        when(operationalSettingsRepository.findById(OperationalSettingsService.SINGLETON_ID)).thenReturn(Optional.empty());
        when(operationalSettingsRepository.save(any(OperationalSettings.class))).thenAnswer(inv -> inv.getArgument(0));

        RateLimitSettingsRequest request = new RateLimitSettingsRequest();
        request.setRegisterIpCapacity(1);
        request.setRegisterIpWindowMinutes(1);
        request.setRegisterEmailCapacity(1);
        request.setRegisterEmailWindowMinutes(1);
        request.setLoginIpCapacity(1);
        request.setLoginIpWindowMinutes(1);
        request.setLoginEmailCapacity(1);
        request.setLoginEmailWindowMinutes(1);
        request.setPhoneOtpCapacity(1);
        request.setPhoneOtpWindowMinutes(1);

        OperationalSettingsResponse response = operationalSettingsService.updateRateLimitSettings(request, "ops-1");

        assertThat(response.getRateLimitRegisterIpCapacity()).isEqualTo(1);
        verify(rateLimiterService).resetAll();
    }

    @Test
    void updatePaymentGatewaySettingsPersistsProvider() {
        when(operationalSettingsRepository.findById(OperationalSettingsService.SINGLETON_ID)).thenReturn(Optional.empty());
        when(operationalSettingsRepository.save(any(OperationalSettings.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentGatewaySettingsRequest request = new PaymentGatewaySettingsRequest();
        request.setActiveProvider(DomainEnums.PaymentGatewayType.RAZORPAY);

        OperationalSettingsResponse response = operationalSettingsService.updatePaymentGatewaySettings(request, "ops-1");

        assertThat(response.getActivePaymentGatewayProvider()).isEqualTo(DomainEnums.PaymentGatewayType.RAZORPAY);
    }

    @Test
    void updateAccountLimitsPersistsAllFourFields() {
        when(operationalSettingsRepository.findById(OperationalSettingsService.SINGLETON_ID)).thenReturn(Optional.empty());
        when(operationalSettingsRepository.save(any(OperationalSettings.class))).thenAnswer(inv -> inv.getArgument(0));

        AccountLimitsRequest request = new AccountLimitsRequest();
        request.setPhoneOtpExpiryMinutes(10);
        request.setMaxPhotoSizeBytes(10L * 1024 * 1024);
        request.setMaxPhotosPerProfile(8);
        request.setMaxProfilesPerDigestRun(5000);

        OperationalSettingsResponse response = operationalSettingsService.updateAccountLimits(request, "ops-1");

        assertThat(response.getPhoneOtpExpiryMinutes()).isEqualTo(10);
        assertThat(response.getMaxPhotoSizeBytes()).isEqualTo(10L * 1024 * 1024);
        assertThat(response.getMaxPhotosPerProfile()).isEqualTo(8);
        assertThat(response.getMaxProfilesPerDigestRun()).isEqualTo(5000);
    }
}
