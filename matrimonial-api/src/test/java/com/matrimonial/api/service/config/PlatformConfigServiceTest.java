package com.matrimonial.api.service.config;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PlatformConfigOption;
import com.matrimonial.api.dto.CreatePlatformConfigOptionRequest;
import com.matrimonial.api.dto.PlatformConfigOptionResponse;
import com.matrimonial.api.exception.DuplicatePlatformConfigOptionException;
import com.matrimonial.api.exception.PlatformConfigOptionNotFoundException;
import com.matrimonial.api.repository.PlatformConfigOptionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PlatformConfigServiceTest {

    @Mock
    private PlatformConfigOptionRepository platformConfigOptionRepository;

    private PlatformConfigService platformConfigService;

    @BeforeEach
    void setUp() {
        platformConfigService = new PlatformConfigService(platformConfigOptionRepository);
    }

    private PlatformConfigOption option(String id, String value, int displayOrder, boolean active) {
        return PlatformConfigOption.builder().id(id).category(DomainEnums.ConfigCategory.COMMUNITY)
                .value(value).displayOrder(displayOrder).active(active)
                .createdAt(Instant.now()).updatedAt(Instant.now()).build();
    }

    @Test
    void listActiveOptionsSortsByDisplayOrderThenValue() {
        when(platformConfigOptionRepository.findByCategoryAndActiveTrue(DomainEnums.ConfigCategory.COMMUNITY))
                .thenReturn(List.of(option("o2", "Zeta", 1, true), option("o1", "Alpha", 0, true), option("o3", "Beta", 1, true)));

        List<PlatformConfigOptionResponse> results = platformConfigService.listActiveOptions(DomainEnums.ConfigCategory.COMMUNITY, PageRequest.of(0, 20)).getContent();

        assertThat(results).extracting(PlatformConfigOptionResponse::getValue).containsExactly("Alpha", "Beta", "Zeta");
    }

    @Test
    void listAllOptionsIncludesInactive() {
        when(platformConfigOptionRepository.findByCategory(DomainEnums.ConfigCategory.COMMUNITY))
                .thenReturn(List.of(option("o1", "Alpha", 0, true), option("o2", "Beta", 1, false)));

        List<PlatformConfigOptionResponse> results = platformConfigService.listAllOptions(DomainEnums.ConfigCategory.COMMUNITY, PageRequest.of(0, 20)).getContent();

        assertThat(results).hasSize(2);
        assertThat(results).extracting(PlatformConfigOptionResponse::isActive).containsExactly(true, false);
    }

    @Test
    void createOptionSavesActiveOptionByDefault() {
        when(platformConfigOptionRepository.existsByCategoryAndValueIgnoreCase(DomainEnums.ConfigCategory.COMMUNITY, "Telugu"))
                .thenReturn(false);
        when(platformConfigOptionRepository.save(any(PlatformConfigOption.class))).thenAnswer(inv -> inv.getArgument(0));

        CreatePlatformConfigOptionRequest request = new CreatePlatformConfigOptionRequest();
        request.setCategory(DomainEnums.ConfigCategory.COMMUNITY);
        request.setValue("Telugu");

        PlatformConfigOptionResponse response = platformConfigService.createOption(request);

        assertThat(response.isActive()).isTrue();
        assertThat(response.getValue()).isEqualTo("Telugu");

        ArgumentCaptor<PlatformConfigOption> captor = ArgumentCaptor.forClass(PlatformConfigOption.class);
        verify(platformConfigOptionRepository).save(captor.capture());
        assertThat(captor.getValue().isActive()).isTrue();
    }

    @Test
    void createOptionRejectsDuplicateValueInSameCategoryCaseInsensitive() {
        when(platformConfigOptionRepository.existsByCategoryAndValueIgnoreCase(DomainEnums.ConfigCategory.COMMUNITY, "telugu"))
                .thenReturn(true);

        CreatePlatformConfigOptionRequest request = new CreatePlatformConfigOptionRequest();
        request.setCategory(DomainEnums.ConfigCategory.COMMUNITY);
        request.setValue("telugu");

        assertThatThrownBy(() -> platformConfigService.createOption(request))
                .isInstanceOf(DuplicatePlatformConfigOptionException.class);

        verify(platformConfigOptionRepository, never()).save(any());
    }

    @Test
    void activateSetsOptionActive() {
        PlatformConfigOption inactive = option("o1", "Alpha", 0, false);
        when(platformConfigOptionRepository.findById("o1")).thenReturn(Optional.of(inactive));
        when(platformConfigOptionRepository.save(any(PlatformConfigOption.class))).thenAnswer(inv -> inv.getArgument(0));

        PlatformConfigOptionResponse response = platformConfigService.activate("o1");

        assertThat(response.isActive()).isTrue();
    }

    @Test
    void deactivateSetsOptionInactive() {
        PlatformConfigOption active = option("o1", "Alpha", 0, true);
        when(platformConfigOptionRepository.findById("o1")).thenReturn(Optional.of(active));
        when(platformConfigOptionRepository.save(any(PlatformConfigOption.class))).thenAnswer(inv -> inv.getArgument(0));

        PlatformConfigOptionResponse response = platformConfigService.deactivate("o1");

        assertThat(response.isActive()).isFalse();
    }

    @Test
    void activateThrowsWhenOptionMissing() {
        when(platformConfigOptionRepository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> platformConfigService.activate("missing"))
                .isInstanceOf(PlatformConfigOptionNotFoundException.class);
    }

    private PlatformConfigOption child(String id, DomainEnums.ConfigCategory category, String value, String parent) {
        return PlatformConfigOption.builder().id(id).category(category).value(value).parentValue(parent).displayOrder(1).active(true)
                .createdAt(Instant.now()).updatedAt(Instant.now()).build();
    }

    @Test
    void listActiveOptionsOfAParentReturnsOnlyItsChildren() {
        when(platformConfigOptionRepository.findByCategoryAndActiveTrue(DomainEnums.ConfigCategory.CITY)).thenReturn(List.of(
                child("c1", DomainEnums.ConfigCategory.CITY, "Pune", "Maharashtra"),
                child("c2", DomainEnums.ConfigCategory.CITY, "Mysuru", "Karnataka"),
                child("c3", DomainEnums.ConfigCategory.CITY, "Mumbai", "maharashtra")));

        List<PlatformConfigOptionResponse> results =
                platformConfigService.listActiveOptions(DomainEnums.ConfigCategory.CITY, " Maharashtra ", PageRequest.of(0, 20)).getContent();

        assertThat(results).extracting(PlatformConfigOptionResponse::getValue).containsExactly("Mumbai", "Pune");
        assertThat(results).extracting(PlatformConfigOptionResponse::getParentValue).containsOnly("Maharashtra", "maharashtra");
    }

    @Test
    void aBlankParentReturnsTheWholeList() {
        when(platformConfigOptionRepository.findByCategoryAndActiveTrue(DomainEnums.ConfigCategory.STATE)).thenReturn(List.of(
                child("s1", DomainEnums.ConfigCategory.STATE, "Goa", "India"), child("s2", DomainEnums.ConfigCategory.STATE, "Kerala", "India")));

        assertThat(platformConfigService.listActiveOptions(DomainEnums.ConfigCategory.STATE, " ", PageRequest.of(0, 20)).getContent()).hasSize(2);
    }

    @Test
    void aStateOrCityMustBeAddedUnderItsParent() {
        CreatePlatformConfigOptionRequest request = new CreatePlatformConfigOptionRequest();
        request.setCategory(DomainEnums.ConfigCategory.CITY);
        request.setValue("Pune");

        assertThatThrownBy(() -> platformConfigService.createOption(request))
                .isInstanceOf(com.matrimonial.api.exception.PlatformConfigParentRequiredException.class);
        verify(platformConfigOptionRepository, never()).save(any());
    }

    @Test
    void theSameCityNameIsAllowedUnderDifferentStatesButNotTwiceUnderOne() {
        when(platformConfigOptionRepository.findByCategory(DomainEnums.ConfigCategory.CITY)).thenReturn(List.of(
                child("c1", DomainEnums.ConfigCategory.CITY, "Aurangabad", "Maharashtra")));
        when(platformConfigOptionRepository.save(any(PlatformConfigOption.class))).thenAnswer(inv -> inv.getArgument(0));

        CreatePlatformConfigOptionRequest other = new CreatePlatformConfigOptionRequest();
        other.setCategory(DomainEnums.ConfigCategory.CITY);
        other.setValue("Aurangabad");
        other.setParentValue("Bihar");
        assertThat(platformConfigService.createOption(other).getParentValue()).isEqualTo("Bihar");

        CreatePlatformConfigOptionRequest same = new CreatePlatformConfigOptionRequest();
        same.setCategory(DomainEnums.ConfigCategory.CITY);
        same.setValue("aurangabad");
        same.setParentValue("maharashtra");
        assertThatThrownBy(() -> platformConfigService.createOption(same)).isInstanceOf(DuplicatePlatformConfigOptionException.class);
    }

    @Test
    void aParentIsIgnoredOnAListWithoutAHierarchy() {
        when(platformConfigOptionRepository.existsByCategoryAndValueIgnoreCase(DomainEnums.ConfigCategory.GOTHRAM, "Atri")).thenReturn(false);
        when(platformConfigOptionRepository.save(any(PlatformConfigOption.class))).thenAnswer(inv -> inv.getArgument(0));

        CreatePlatformConfigOptionRequest request = new CreatePlatformConfigOptionRequest();
        request.setCategory(DomainEnums.ConfigCategory.GOTHRAM);
        request.setValue("Atri");
        request.setParentValue("ignored");

        assertThat(platformConfigService.createOption(request).getParentValue()).isNull();
    }
}
