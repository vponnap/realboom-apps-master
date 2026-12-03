package com.railcab.reports.setup.merchant.repository.mongo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.query.Query;

import com.railcab.reports.mongo.ReportsMongoTemplate;
import com.railcab.reports.setup.merchant.model.MerchantDirectoryEntry;
import com.railcab.reports.setup.merchant.repository.MerchantDirectorySearchFilter;

@ExtendWith(MockitoExtension.class)
class MerchantDirectoryMongoRepositoryAdapterTest {

    @Mock
    private ReportsMongoTemplate<MerchantDirectoryEntry> template;

    private MerchantDirectoryMongoRepositoryAdapter adapter;

    @BeforeEach
    void setUp() {
        adapter = new MerchantDirectoryMongoRepositoryAdapter(template);
    }

    private static MerchantDirectoryEntry entry(String mid) {
        MerchantDirectoryEntry e = new MerchantDirectoryEntry();
        e.setMid(mid);
        return e;
    }

    private Query capturedFind() {
        ArgumentCaptor<Query> q = ArgumentCaptor.forClass(Query.class);
        verify(template).find(q.capture(), eq(MerchantDirectoryEntry.class));
        return q.getValue();
    }

    @Test
    void saveAndUpdateDelegate() {
        MerchantDirectoryEntry e = entry("A");
        when(template.createRecord(e)).thenReturn(e);
        when(template.updateRecord(e, MerchantDirectoryEntry.class)).thenReturn(e);

        assertThat(adapter.save(e)).isSameAs(e);
        assertThat(adapter.update(e)).isSameAs(e);
    }

    @Test
    void findAllMidsProjectsMidAndDeduplicates() {
        when(template.find(any(Query.class), eq(MerchantDirectoryEntry.class)))
                .thenReturn(List.of(entry("A"), entry("A"), entry(null), entry("B")));

        assertThat(adapter.findAllMids()).containsExactly("A", "B");
        assertThat(capturedFind().getFieldsObject()).containsEntry("mid", 1);
    }

    @Test
    void findAllMidsByProductNameRequiresProduct() {
        assertThat(adapter.findAllMidsByProductName("")).isEmpty();
        verifyNoInteractions(template);
    }

    @Test
    void findAllMidsByProductNameFiltersOnProduct() {
        when(template.find(any(Query.class), eq(MerchantDirectoryEntry.class))).thenReturn(List.of(entry("A"), entry(null)));

        assertThat(adapter.findAllMidsByProductName("P")).containsExactly("A");
        assertThat(capturedFind().getQueryObject()).containsEntry("productName", "P");
    }

    @Test
    void findByIdentityMatchesIdMerchantIdOrMidAndOptionallyProduct() {
        MerchantDirectoryEntry e = entry("A");
        when(template.findOne(any(Query.class), eq(MerchantDirectoryEntry.class))).thenReturn(e).thenReturn(null);

        assertThat(adapter.findByIdentity("x", "P")).contains(e);
        assertThat(adapter.findByIdentity("x", null)).isEmpty();

        ArgumentCaptor<Query> q = ArgumentCaptor.forClass(Query.class);
        verify(template, times(2)).findOne(q.capture(), eq(MerchantDirectoryEntry.class));
        assertThat(q.getAllValues().get(0).getQueryObject()).containsKey("$and");
        assertThat(q.getAllValues().get(1).getQueryObject()).containsKey("$or");
    }

    @Test
    void searchAppliesOnlyPresentFiltersAndPagination() {
        when(template.find(any(Query.class), eq(MerchantDirectoryEntry.class))).thenReturn(List.of(entry("A")));

        List<MerchantDirectoryEntry> out = adapter.search(
                new MerchantDirectorySearchFilter("P", "m", "mid", "n", "ACTIVE", "S", "t", "o"), 2, 5000);

        assertThat(out).hasSize(1);
        Query q = capturedFind();
        Document obj = q.getQueryObject();
        assertThat(obj).containsEntry("productName", "P").containsEntry("merchantId", "m").containsEntry("mid", "mid")
                .containsEntry("organizationId", "o").containsEntry("tenantId", "t");
        assertThat(q.getLimit()).isEqualTo(1000);
        assertThat(q.getSkip()).isEqualTo(2000);
    }

    @Test
    void searchWithEmptyFilterAndInvalidPagingUsesDefaults() {
        when(template.find(any(Query.class), eq(MerchantDirectoryEntry.class))).thenReturn(List.of());

        adapter.search(new MerchantDirectorySearchFilter(null, " ", null, null, null, null, null, null), -1, 0);

        Query q = capturedFind();
        assertThat(q.getQueryObject()).isEmpty();
        assertThat(q.getSkip()).isZero();
        assertThat(q.getLimit()).isEqualTo(1000);
    }

    @Test
    void findByProductNameAndMidBuildsCompositeCriteria() {
        MerchantDirectoryEntry e = entry("A");
        when(template.findOne(any(Query.class), eq(MerchantDirectoryEntry.class))).thenReturn(e);

        Optional<MerchantDirectoryEntry> found = adapter.findByProductNameAndMid("P", "A");

        assertThat(found).contains(e);
    }

    @Test
    void findPageAfterMidAddsCursorWhenPresent() {
        when(template.find(any(Query.class), eq(MerchantDirectoryEntry.class))).thenReturn(List.of());

        adapter.findPageByProductNameAfterMid("P", "A", 7);
        adapter.findPageByProductNameAfterMid("P", null, 7);

        ArgumentCaptor<Query> q = ArgumentCaptor.forClass(Query.class);
        verify(template, times(2)).find(q.capture(), eq(MerchantDirectoryEntry.class));
        assertThat(q.getAllValues().get(0).getQueryObject().get("mid")).isNotNull();
        assertThat(q.getAllValues().get(1).getQueryObject().get("mid")).isNull();
        assertThat(q.getAllValues().get(0).getLimit()).isEqualTo(7);
    }
}
