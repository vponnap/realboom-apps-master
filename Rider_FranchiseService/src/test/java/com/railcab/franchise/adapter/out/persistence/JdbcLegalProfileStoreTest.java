package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;

import com.railcab.franchise.domain.legal.AddressKind;
import com.railcab.franchise.domain.legal.LegalEntityType;
import com.railcab.franchise.domain.legal.LegalProfile;
import com.railcab.franchise.domain.legal.LegalProfile.Address;
import com.railcab.franchise.domain.legal.LegalProfile.TaxId;
import com.railcab.franchise.domain.legal.TaxIdType;
import com.railcab.franchise.support.PostgresTestDatabase;

/** The legal profile store on a real PostgreSQL with the V15 migration: insert, read, versioned replace, constraints, organizations apart. */
class JdbcLegalProfileStoreTest {

    private static final String A = "org-a";
    private static final String B = "org-b";
    private static final Instant NOW = PostgresTestDatabase.NOW;
    private static final Instant LATER = NOW.plusSeconds(60);

    private PostgresTestDatabase db;
    private JdbcLegalProfileStore store;

    @BeforeEach
    void setUp() {
        db = PostgresTestDatabase.fresh();
        store = new JdbcLegalProfileStore(db.jdbc());
        new JdbcFranchiseStore(db.jdbc(), PostgresTestDatabase.CLOCK).insert(A, "f-a", "RBM-00001", "owner-a");
        new JdbcFranchiseStore(db.jdbc(), PostgresTestDatabase.CLOCK).insert(B, "f-b", "RBM-00001", "owner-b");
    }

    private static LegalProfile profile(String legalName, List<TaxId> taxIds, List<Address> addresses) {
        return new LegalProfile(LegalEntityType.PRIVATE_COMPANY, legalName, "Acme Rides", "U12345KA2020PTC123456", "IN", true,
                taxIds, addresses, null, null, null);
    }

    private static final Address REGISTERED = new Address(AddressKind.REGISTERED, "12 MG Road", null, "Bengaluru", "Karnataka", "560001", "IN");
    private static final Address OPERATING = new Address(AddressKind.OPERATING, "1 High St", "Floor 2", "London", null, "SW1A 1AA", "GB");

    @Test
    void nothingSavedIsEmpty() {
        assertThat(store.find(A, "f-a")).isEmpty();
    }

    @Test
    void aFirstSaveIsReadBackWithVersionOneAndItsIdsAndAddressesInAStableOrder() {
        assertThat(store.insert(A, "f-a", profile("Acme Mobility Pvt Ltd",
                List.of(new TaxId(TaxIdType.GSTIN, "29ABCDE1234F1Z5"), new TaxId(TaxIdType.PAN, "ABCDE1234F")),
                List.of(OPERATING, REGISTERED)), "admin-1", NOW)).isTrue();

        LegalProfile read = store.find(A, "f-a").orElseThrow();

        assertThat(read.entityType()).isEqualTo(LegalEntityType.PRIVATE_COMPANY);
        assertThat(read.legalName()).isEqualTo("Acme Mobility Pvt Ltd");
        assertThat(read.tradingName()).isEqualTo("Acme Rides");
        assertThat(read.registrationNumber()).isEqualTo("U12345KA2020PTC123456");
        assertThat(read.registrationCountry()).isEqualTo("IN");
        assertThat(read.taxRegistered()).isTrue();
        assertThat(read.taxIds()).containsExactly(new TaxId(TaxIdType.PAN, "ABCDE1234F"), new TaxId(TaxIdType.GSTIN, "29ABCDE1234F1Z5"));
        assertThat(read.addresses()).containsExactly(REGISTERED, OPERATING);
        assertThat(read.version()).isEqualTo(1L);
        assertThat(read.updatedAt()).isEqualTo(NOW);
        assertThat(read.updatedBy()).isEqualTo("admin-1");
    }

    @Test
    void aSecondFirstSaveIsRefusedAndChangesNothing() {
        store.insert(A, "f-a", profile("First", List.of(), List.of()), "admin-1", NOW);

        assertThat(store.insert(A, "f-a", profile("Second", List.of(new TaxId(TaxIdType.PAN, "ABCDE1234F")), List.of()), "admin-2", LATER)).isFalse();

        LegalProfile read = store.find(A, "f-a").orElseThrow();
        assertThat(read.legalName()).isEqualTo("First");
        assertThat(read.taxIds()).isEmpty();
    }

    @Test
    void anUpdateReplacesEverythingAsSetsAndMovesTheVersionOn() {
        store.insert(A, "f-a", profile("Acme", List.of(new TaxId(TaxIdType.PAN, "ABCDE1234F"), new TaxId(TaxIdType.TAN, "ABCD12345E")),
                List.of(REGISTERED, OPERATING)), "admin-1", NOW);
        LegalProfile changed = new LegalProfile(null, "Acme 2", null, null, null, false, List.of(new TaxId(TaxIdType.TAX_ID, "XYZ123")),
                List.of(OPERATING), null, null, null);

        assertThat(store.update(A, "f-a", changed, 1, "owner-a", LATER)).isTrue();

        LegalProfile read = store.find(A, "f-a").orElseThrow();
        assertThat(read.entityType()).isNull();
        assertThat(read.legalName()).isEqualTo("Acme 2");
        assertThat(read.tradingName()).isNull();
        assertThat(read.taxRegistered()).isFalse();
        assertThat(read.taxIds()).containsExactly(new TaxId(TaxIdType.TAX_ID, "XYZ123"));
        assertThat(read.addresses()).containsExactly(OPERATING);
        assertThat(read.version()).isEqualTo(2L);
        assertThat(read.updatedAt()).isEqualTo(LATER);
        assertThat(read.updatedBy()).isEqualTo("owner-a");
    }

    @Test
    void anUpdateWithAStaleVersionOrWithoutAProfileChangesNothing() {
        assertThat(store.update(A, "f-a", profile("None", List.of(), List.of()), 1, "admin-1", NOW)).isFalse();
        store.insert(A, "f-a", profile("Acme", List.of(new TaxId(TaxIdType.PAN, "ABCDE1234F")), List.of(REGISTERED)), "admin-1", NOW);
        store.update(A, "f-a", profile("Acme v2", List.of(new TaxId(TaxIdType.PAN, "ABCDE1234F")), List.of(REGISTERED)), 1, "admin-1", NOW);

        assertThat(store.update(A, "f-a", profile("Stale", List.of(), List.of()), 1, "admin-2", LATER)).isFalse();

        LegalProfile read = store.find(A, "f-a").orElseThrow();
        assertThat(read.legalName()).isEqualTo("Acme v2");
        assertThat(read.version()).isEqualTo(2L);
        assertThat(read.taxIds()).hasSize(1);
        assertThat(read.addresses()).hasSize(1);
    }

    @Test
    void organizationsStayApart() {
        store.insert(A, "f-a", profile("A's profile", List.of(new TaxId(TaxIdType.PAN, "ABCDE1234F")), List.of(REGISTERED)), "admin-a", NOW);

        // Organization B cannot read, overwrite or create a profile for A's franchise.
        assertThat(store.find(B, "f-a")).isEmpty();
        assertThat(store.update(B, "f-a", profile("B was here", List.of(), List.of()), 1, "admin-b", LATER)).isFalse();
        assertThat(store.find(A, "f-a").orElseThrow().legalName()).isEqualTo("A's profile");

        store.insert(B, "f-b", profile("B's profile", List.of(), List.of()), "admin-b", NOW);
        assertThat(store.find(A, "f-b")).isEmpty();
        assertThat(store.find(B, "f-b").orElseThrow().legalName()).isEqualTo("B's profile");
        assertThat(store.find(A, "f-a").orElseThrow().taxIds()).hasSize(1);
    }

    @Test
    void theSchemaRefusesUnknownEntityTypesAndAddressKindsAndAProfileForAMissingFranchise() {
        assertThatThrownBy(() -> db.jdbc().update("""
                insert into franchise_legal_profile (franchise_id, tenant_id, entity_type, version, updated_at)
                values ('f-a', :t, 'TRUST', 1, now())""", new MapSqlParameterSource("t", A)))
                .isInstanceOf(DataIntegrityViolationException.class);
        store.insert(A, "f-a", profile("Acme", List.of(), List.of()), "admin-1", NOW);
        assertThatThrownBy(() -> db.jdbc().update("""
                insert into franchise_address (franchise_id, tenant_id, kind, line1, city, country)
                values ('f-a', :t, 'BILLING', 'L1', 'City', 'IN')""", new MapSqlParameterSource("t", A)))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> store.insert(A, "no-such-franchise", profile("Ghost", List.of(), List.of()), "admin-1", NOW))
                .isInstanceOf(DataIntegrityViolationException.class);
        // A tax id can only hang off a profile of the same organization.
        assertThatThrownBy(() -> db.jdbc().update("""
                insert into franchise_tax_id (franchise_id, tenant_id, tax_type, tax_value) values ('f-a', :t, 'PAN', 'ABCDE1234F')""",
                new MapSqlParameterSource("t", B))).isInstanceOf(DataIntegrityViolationException.class);
    }
}
