package com.matrimonial.api.service.config;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PlatformConfigOption;
import com.matrimonial.api.dto.CreatePlatformConfigOptionRequest;
import com.matrimonial.api.dto.PlatformConfigOptionResponse;
import com.matrimonial.api.exception.DuplicatePlatformConfigOptionException;
import com.matrimonial.api.exception.PlatformConfigOptionNotFoundException;
import com.matrimonial.api.exception.PlatformConfigParentRequiredException;
import com.matrimonial.api.repository.PlatformConfigOptionRepository;
import com.matrimonial.api.util.InMemoryPaginator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;

/**
 * Ops-managed dropdown option lists for the free-text profile fields (community, religion,
 * education, profession, mother tongue, gothram, nakshatra, country, state, city). Advisory only - these options populate client
 * dropdowns but are never enforced as a hard constraint on Profile's own fields, which stay
 * plain free-text as they are today.
 */
@Service
@RequiredArgsConstructor
public class PlatformConfigService {

    private final PlatformConfigOptionRepository platformConfigOptionRepository;

    /** The lists whose options sit under a parent option. */
    private static final java.util.Set<DomainEnums.ConfigCategory> HIERARCHICAL =
            java.util.EnumSet.of(DomainEnums.ConfigCategory.STATE, DomainEnums.ConfigCategory.CITY);

    private static final Comparator<PlatformConfigOptionResponse> DISPLAY_ORDER =
            Comparator.comparingInt(PlatformConfigOptionResponse::getDisplayOrder).thenComparing(PlatformConfigOptionResponse::getValue);

    public Page<PlatformConfigOptionResponse> listActiveOptions(DomainEnums.ConfigCategory category, Pageable pageable) {
        return listActiveOptions(category, null, pageable);
    }

    /** The active options of a list; with {@code parentValue} only those under that parent (a country's states, a state's cities). */
    public Page<PlatformConfigOptionResponse> listActiveOptions(DomainEnums.ConfigCategory category, String parentValue, Pageable pageable) {
        List<PlatformConfigOptionResponse> active = platformConfigOptionRepository.findByCategoryAndActiveTrue(category).stream()
                .filter(option -> parentValue == null || parentValue.isBlank() || parentValue.trim().equalsIgnoreCase(option.getParentValue()))
                .map(this::toResponse)
                .toList();
        return InMemoryPaginator.paginate(active, pageable, DISPLAY_ORDER);
    }

    public Page<PlatformConfigOptionResponse> listAllOptions(DomainEnums.ConfigCategory category, Pageable pageable) {
        List<PlatformConfigOptionResponse> all = platformConfigOptionRepository.findByCategory(category).stream()
                .map(this::toResponse)
                .toList();
        return InMemoryPaginator.paginate(all, pageable, DISPLAY_ORDER);
    }

    public PlatformConfigOptionResponse createOption(CreatePlatformConfigOptionRequest request) {
        String parent = HIERARCHICAL.contains(request.getCategory()) && request.getParentValue() != null && !request.getParentValue().isBlank()
                ? request.getParentValue().trim() : null;
        if (HIERARCHICAL.contains(request.getCategory()) && parent == null) {
            throw new PlatformConfigParentRequiredException(request.getCategory());
        }
        // A state or city name may repeat under different parents, so those lists are checked per parent.
        boolean duplicate = parent == null
                ? platformConfigOptionRepository.existsByCategoryAndValueIgnoreCase(request.getCategory(), request.getValue())
                : platformConfigOptionRepository.findByCategory(request.getCategory()).stream()
                        .anyMatch(o -> o.getValue().equalsIgnoreCase(request.getValue()) && parent.equalsIgnoreCase(o.getParentValue()));
        if (duplicate) {
            throw new DuplicatePlatformConfigOptionException();
        }

        Instant now = Instant.now();
        PlatformConfigOption option = PlatformConfigOption.builder()
                .category(request.getCategory())
                .value(request.getValue())
                .parentValue(parent)
                .active(true)
                .displayOrder(request.getDisplayOrder())
                .createdAt(now)
                .updatedAt(now)
                .build();

        return toResponse(platformConfigOptionRepository.save(option));
    }

    public PlatformConfigOptionResponse activate(String id) {
        return setActive(id, true);
    }

    public PlatformConfigOptionResponse deactivate(String id) {
        return setActive(id, false);
    }

    private PlatformConfigOptionResponse setActive(String id, boolean active) {
        PlatformConfigOption option = platformConfigOptionRepository.findById(id)
                .orElseThrow(PlatformConfigOptionNotFoundException::new);
        option.setActive(active);
        option.setUpdatedAt(Instant.now());
        return toResponse(platformConfigOptionRepository.save(option));
    }

    private PlatformConfigOptionResponse toResponse(PlatformConfigOption option) {
        return PlatformConfigOptionResponse.builder()
                .id(option.getId())
                .category(option.getCategory())
                .value(option.getValue())
                .parentValue(option.getParentValue())
                .active(option.isActive())
                .displayOrder(option.getDisplayOrder())
                .build();
    }
}
