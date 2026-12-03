package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.franchise.application.FranchiseLegalProfileService;
import com.railcab.franchise.application.FranchiseLegalProfileUseCase;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.legal.LegalProfile;
import com.railcab.franchise.domain.legal.LegalProfileConstants;
import com.railcab.franchise.domain.legal.LegalProfileDraft;
import com.railcab.franchise.domain.legal.LegalProfileDraft.AddressDraft;
import com.railcab.franchise.domain.legal.LegalProfileDraft.TaxIdDraft;
import com.railcab.franchise.support.PostgresTestDatabase;
import com.railcab.franchise.support.RecordingAudit;

/**
 * The legal profile use case on a real PostgreSQL with the real franchise and profile stores: the whole save/read cycle, optimistic
 * locking, the owner's access and organization isolation (organization A's franchise profile is invisible to organization B).
 */
class LegalProfileOnPostgresTest {

    private static final String A = "org-a";
    private static final String B = "org-b";

    private RecordingAudit audit;
    private FranchiseLegalProfileUseCase service;

    @BeforeEach
    void setUp() {
        PostgresTestDatabase db = PostgresTestDatabase.fresh();
        JdbcFranchiseStore franchises = new JdbcFranchiseStore(db.jdbc(), PostgresTestDatabase.CLOCK);
        franchises.insert(A, "f-a", "RBM-00001", "owner-a");
        franchises.insert(B, "f-b", "RBM-00001", "owner-b");
        audit = new RecordingAudit();
        service = new FranchiseLegalProfileService(franchises, new JdbcLegalProfileStore(db.jdbc()), audit, db.transaction(),
                PostgresTestDatabase.CLOCK);
    }

    private static LegalProfileDraft draft(String legalName, Long version) {
        return new LegalProfileDraft("private_company", legalName, null, "U12345KA2020PTC123456", "in", true,
                List.of(new TaxIdDraft("PAN", "abcde 1234f"), new TaxIdDraft("GSTIN", "29ABCDE1234F1Z5")),
                List.of(new AddressDraft("REGISTERED", "12 MG Road", null, "Bengaluru", "Karnataka", "560001", "IN")), version);
    }

    @Test
    void saveReadAndUpdateCycle() {
        assertThat(service.get(A, "f-a")).isEqualTo(LegalProfile.empty());

        LegalProfile first = service.update(A, "admin-a", "f-a", draft("Acme Mobility Pvt Ltd", null));
        assertThat(first.version()).isEqualTo(1L);
        assertThat(first.taxIds()).extracting(LegalProfile.TaxId::value).containsExactly("ABCDE1234F", "29ABCDE1234F1Z5");
        assertThat(first.updatedAt()).isEqualTo(PostgresTestDatabase.NOW);
        assertThat(first.updatedBy()).isEqualTo("admin-a");

        LegalProfile second = service.updateMine(A, "owner-a", "f-a", draft("Acme Mobility Ltd", 1L));
        assertThat(second.version()).isEqualTo(2L);
        assertThat(service.getMine(A, "owner-a", "f-a").legalName()).isEqualTo("Acme Mobility Ltd");
        assertThat(audit.actions()).containsExactly(LegalProfileConstants.AUDIT_CREATED, LegalProfileConstants.AUDIT_UPDATED);
        assertThat(((LegalProfile) audit.last().before()).legalName()).isEqualTo("Acme Mobility Pvt Ltd");
        assertThat(((LegalProfile) audit.last().after()).legalName()).isEqualTo("Acme Mobility Ltd");
    }

    @Test
    void aStaleSaveIsA409AndLeavesTheProfileAsItWas() {
        service.update(A, "admin-a", "f-a", draft("v1", null));
        service.update(A, "admin-a", "f-a", draft("v2", 1L));

        assertThatThrownBy(() -> service.update(A, "admin-a", "f-a", draft("stale", 1L)))
                .isInstanceOfSatisfying(FranchiseException.class, e -> {
                    assertThat(e.kind()).isEqualTo(FranchiseException.Kind.CONFLICT);
                    assertThat(e.getMessage()).isEqualTo(LegalProfileConstants.STALE_VERSION);
                });
        assertThatThrownBy(() -> service.update(A, "admin-a", "f-a", draft("first again", null))).isInstanceOf(FranchiseException.class);
        assertThat(service.get(A, "f-a").legalName()).isEqualTo("v2");
        assertThat(service.get(A, "f-a").version()).isEqualTo(2L);
    }

    @Test
    void organizationAsFranchiseProfileIsInvisibleToOrganizationB() {
        service.update(A, "admin-a", "f-a", draft("A's legal name", null));

        // B's administrator and B's sessions of A's owner see no franchise f-a at all.
        assertNotFound(() -> service.get(B, "f-a"));
        assertNotFound(() -> service.update(B, "admin-b", "f-a", draft("B was here", 1L)));
        assertNotFound(() -> service.getMine(B, "owner-a", "f-a"));
        assertNotFound(() -> service.updateMine(B, "owner-a", "f-a", draft("B was here", 1L)));
        // B's own franchise has no profile; A's is untouched.
        assertThat(service.get(B, "f-b")).isEqualTo(LegalProfile.empty());
        assertThat(service.get(A, "f-a").legalName()).isEqualTo("A's legal name");
        assertThat(service.get(A, "f-a").version()).isEqualTo(1L);
    }

    @Test
    void anOwnerReachesOnlyTheirOwnFranchise() {
        assertNotFound(() -> service.getMine(A, "owner-b", "f-a"));
        assertNotFound(() -> service.updateMine(A, "owner-b", "f-a", draft("Not mine", null)));
        assertThat(service.get(A, "f-a").version()).isNull();
    }

    private static void assertNotFound(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(FranchiseException.class,
                e -> assertThat(e.kind()).isEqualTo(FranchiseException.Kind.NOT_FOUND));
    }
}
