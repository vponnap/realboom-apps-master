package com.railcab.reports.setup.merchant.repository.jpa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import com.railcab.reports.setup.merchant.model.MerchantDirectoryEntry;
import com.railcab.reports.setup.merchant.persistence.jpa.MerchantDirectoryEntity;
import com.railcab.reports.setup.merchant.repository.MerchantDirectorySearchFilter;
import com.railcab.reports.testsupport.Populator;

@ExtendWith(MockitoExtension.class)
class MerchantDirectoryJpaRepositoryAdapterTest {

    @Mock
    private MerchantDirectoryJpaSpringRepository spring;

    private MerchantDirectoryJpaRepositoryAdapter adapter;

    @BeforeEach
    void setUp() {
        adapter = new MerchantDirectoryJpaRepositoryAdapter(spring);
    }

    private static MerchantDirectoryEntity entity(String id, String product, String mid) {
        return MerchantDirectoryEntity.builder().id(id).productName(product).mid(mid).merchantId("m-" + id).build();
    }

    @Test
    void saveAndUpdateRoundTripEveryField() {
        MerchantDirectoryEntry entry = Populator.populated(MerchantDirectoryEntry.class);
        entry.setOwnerTenantId(null);
        when(spring.save(any(MerchantDirectoryEntity.class))).thenAnswer(i -> i.getArgument(0));

        MerchantDirectoryEntry saved = adapter.save(entry);
        MerchantDirectoryEntry updated = adapter.update(entry);

        assertThat(saved).usingRecursiveComparison().isEqualTo(entry);
        assertThat(updated).usingRecursiveComparison().isEqualTo(entry);
    }

    @Test
    void findAllMidsDropsNullsAndDuplicates() {
        when(spring.findAll()).thenReturn(List.of(entity("1", "P", "A"), entity("2", "P", "A"), entity("3", "P", null),
                entity("4", "P", "B")));

        assertThat(adapter.findAllMids()).containsExactly("A", "B");
    }

    @Test
    void findAllMidsByProductNameReturnsEmptyForBlankProduct() {
        assertThat(adapter.findAllMidsByProductName(" ")).isEmpty();
        assertThat(adapter.findAllMidsByProductName(null)).isEmpty();
        verifyNoInteractions(spring);
    }

    @Test
    void findAllMidsByProductNameFiltersByProduct() {
        when(spring.findByProductName("P")).thenReturn(List.of(entity("1", "P", "A"), entity("2", "P", "A"),
                entity("3", "P", null)));

        assertThat(adapter.findAllMidsByProductName("P")).containsExactly("A");
    }

    @Test
    void findByIdentityWithProductPrefersIdMatchingTheProduct() {
        when(spring.findById("x")).thenReturn(Optional.of(entity("x", "P", "A")));

        Optional<MerchantDirectoryEntry> found = adapter.findByIdentity("x", "P");

        assertThat(found).isPresent();
        assertThat(found.get().getId()).isEqualTo("x");
        verify(spring, never()).findByProductNameAndMerchantId(any(), any());
    }

    @Test
    void findByIdentityWithProductFallsBackToMerchantIdThenMid() {
        when(spring.findById("x")).thenReturn(Optional.of(entity("x", "OTHER", "A")));
        when(spring.findByProductNameAndMerchantId("P", "x")).thenReturn(Optional.empty());
        when(spring.findByProductNameAndMid("P", "x")).thenReturn(Optional.of(entity("y", "P", "x")));

        assertThat(adapter.findByIdentity("x", "P")).get().extracting(MerchantDirectoryEntry::getId).isEqualTo("y");
    }

    @Test
    void findByIdentityWithProductReturnsEmptyWhenNothingMatches() {
        when(spring.findById("x")).thenReturn(Optional.empty());
        when(spring.findByProductNameAndMerchantId("P", "x")).thenReturn(Optional.empty());
        when(spring.findByProductNameAndMid("P", "x")).thenReturn(Optional.empty());

        assertThat(adapter.findByIdentity("x", "P")).isEmpty();
    }

    @Test
    void findByIdentityWithoutProductTriesIdMerchantIdAndMidInOrder() {
        when(spring.findById("x")).thenReturn(Optional.empty());
        when(spring.findByMerchantId("x")).thenReturn(Optional.empty());
        when(spring.findByMid("x")).thenReturn(Optional.of(entity("z", "P", "x")));

        assertThat(adapter.findByIdentity("x", null)).get().extracting(MerchantDirectoryEntry::getId).isEqualTo("z");
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchClampsPageAndSizeAndBuildsSpecification() {
        Page<MerchantDirectoryEntity> page = new PageImpl<>(List.of(entity("1", "P", "A")));
        when(spring.findAll(any(Specification.class), any(Pageable.class))).thenReturn(page);

        List<MerchantDirectoryEntry> result = adapter.search(
                new MerchantDirectorySearchFilter("P", "m", "mid", "name", "ACTIVE", "S", "t", "o"), -3, 5000);

        assertThat(result).hasSize(1);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(spring).findAll(any(Specification.class), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(pageable.getValue().getPageSize()).isEqualTo(1000);
        assertThat(pageable.getValue().getSort().getOrderFor("productName")).isNotNull();
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchDefaultsSizeWhenNotPositiveAndAllowsEmptyFilter() {
        when(spring.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));

        assertThat(adapter.search(new MerchantDirectorySearchFilter(null, null, null, null, null, null, null, null), 2, 0))
                .isEmpty();

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(spring).findAll(any(Specification.class), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isEqualTo(2);
        assertThat(pageable.getValue().getPageSize()).isEqualTo(1000);
    }

    @Test
    void findByProductNameAndMidMapsEntity() {
        when(spring.findByProductNameAndMid("P", "A")).thenReturn(Optional.of(entity("1", "P", "A")));

        assertThat(adapter.findByProductNameAndMid("P", "A")).get().extracting(MerchantDirectoryEntry::getMid)
                .isEqualTo("A");
    }

    @Test
    void findPageAfterMidUsesCursorOnlyWhenPresent() {
        when(spring.findByProductNameAndMidGreaterThanOrderByMidAsc(eq("P"), eq("A"), any(Pageable.class)))
                .thenReturn(List.of(entity("2", "P", "B")));
        when(spring.findByProductNameOrderByMidAsc(eq("P"), any(Pageable.class)))
                .thenReturn(List.of(entity("1", "P", "A")));

        assertThat(adapter.findPageByProductNameAfterMid("P", "A", 10)).extracting(MerchantDirectoryEntry::getMid)
                .containsExactly("B");
        assertThat(adapter.findPageByProductNameAfterMid("P", " ", 10)).extracting(MerchantDirectoryEntry::getMid)
                .containsExactly("A");
    }
}
