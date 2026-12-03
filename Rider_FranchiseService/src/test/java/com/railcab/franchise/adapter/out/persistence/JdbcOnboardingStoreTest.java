package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;

import com.railcab.franchise.domain.onboarding.ActivationState;
import com.railcab.franchise.domain.onboarding.Agreement;
import com.railcab.franchise.domain.onboarding.AgreementRenewal;
import com.railcab.franchise.domain.onboarding.BankAccount;
import com.railcab.franchise.domain.onboarding.KycDocument;
import com.railcab.franchise.domain.onboarding.KycDocumentType;
import com.railcab.franchise.domain.onboarding.MoneyAmount;
import com.railcab.franchise.domain.onboarding.OnboardingStatus;
import com.railcab.franchise.domain.onboarding.ReviewStatus;
import com.railcab.franchise.domain.onboarding.RoutingType;
import com.railcab.franchise.support.PostgresTestDatabase;

/**
 * The onboarding store on a real PostgreSQL with the V16 migration: the onboarding status column and its default, documents, the
 * versioned bank account and agreement, the constraints, and organizations kept apart.
 */
class JdbcOnboardingStoreTest {

    private static final String A = "org-a";
    private static final String B = "org-b";
    private static final Instant NOW = PostgresTestDatabase.NOW;
    private static final Instant LATER = NOW.plusSeconds(60);

    private PostgresTestDatabase db;
    private JdbcOnboardingStore store;
    private JdbcFranchiseStore franchises;

    @BeforeEach
    void setUp() {
        db = PostgresTestDatabase.fresh();
        store = new JdbcOnboardingStore(db.jdbc());
        franchises = new JdbcFranchiseStore(db.jdbc(), PostgresTestDatabase.CLOCK);
        franchises.insert(A, "f-a", "RBM-00001", "owner-a", OnboardingStatus.ONBOARDING);
        franchises.insert(B, "f-b", "RBM-00001", "owner-b", OnboardingStatus.ONBOARDING);
    }

    private static KycDocument doc(String id, KycDocumentType type, Instant at) {
        return new KycDocument(id, type, "ABCDE1234F", "dms-" + id, id + ".pdf", "application/pdf", ReviewStatus.SUBMITTED, null, "owner-a",
                at, null, null);
    }

    private static BankAccount bank(String accountNumber) {
        return new BankAccount("Acme Pvt Ltd", "IN", "INR", "HDFC Bank", accountNumber, null, "HDFC0001234", RoutingType.IFSC, "dms-p",
                "cheque.jpg", ReviewStatus.SUBMITTED, null, null, null, null, null, null);
    }

    private static Agreement agreement(String number, MoneyAmount deposit) {
        return new Agreement(number, LocalDate.parse("2026-10-01"), LocalDate.parse("2026-10-01"), LocalDate.parse("2029-09-30"),
                AgreementRenewal.AUTO, true, deposit, "dms-c", "agreement.pdf", null, null, null);
    }

    @Test
    void aFranchiseInsertedTheOldWayIsOnboardedAndANewOneIsOnboardingUntilActivated() {
        franchises.insert(A, "f-old", "RBM-00002", "owner-a");

        assertThat(store.activation(A, "f-old")).contains(new ActivationState(OnboardingStatus.ONBOARDED, null, null));
        assertThat(franchises.find(A, "f-old").orElseThrow().onboardingStatus()).isEqualTo("ONBOARDED");
        assertThat(store.activation(A, "f-a")).contains(new ActivationState(OnboardingStatus.ONBOARDING, null, null));
        assertThat(franchises.findAnyStatus(A, "f-a").orElseThrow().onboarding()).isTrue();

        assertThat(store.activate(A, "f-a", "admin-1", NOW)).isTrue();
        assertThat(store.activation(A, "f-a")).contains(new ActivationState(OnboardingStatus.ONBOARDED, NOW, "admin-1"));
        assertThat(franchises.list(A, null)).filteredOn(f -> f.unitId().equals("f-a")).singleElement()
                .satisfies(f -> assertThat(f.onboardingStatus()).isEqualTo("ONBOARDED"));
        assertThat(store.activate(A, "f-a", "admin-2", LATER)).as("only once").isFalse();
        assertThat(store.activation(A, "f-a").orElseThrow().activatedBy()).isEqualTo("admin-1");
    }

    @Test
    void anotherOrganizationCannotReadOrActivateTheFranchise() {
        assertThat(store.activation(B, "f-a")).isEmpty();
        assertThat(store.activate(B, "f-a", "admin-b", NOW)).isFalse();
        assertThat(store.activation(A, "f-a").orElseThrow().status()).isEqualTo(OnboardingStatus.ONBOARDING);
    }

    @Test
    void theOnboardingStatusIsChecked() {
        assertThatThrownBy(() -> db.jdbc().update("update franchise set onboarding_status = 'HALF' where id = 'f-a'", new MapSqlParameterSource()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void documentsAreKeptOldestFirstReviewedAndDeletedOnlyWhileNotVerified() {
        store.insertDocument(A, "f-a", doc("d2", KycDocumentType.ADDRESS_PROOF, LATER));
        store.insertDocument(A, "f-a", doc("d1", KycDocumentType.IDENTITY_PROOF, NOW));

        assertThat(store.documents(A, "f-a")).extracting(KycDocument::id).containsExactly("d1", "d2");
        assertThat(store.countDocuments(A, "f-a")).isEqualTo(2);
        KycDocument read = store.document(A, "f-a", "d1").orElseThrow();
        assertThat(read).isEqualTo(doc("d1", KycDocumentType.IDENTITY_PROOF, NOW));

        assertThat(store.reviewDocument(A, "f-a", "d1", ReviewStatus.VERIFIED, null, "admin-1", LATER)).isTrue();
        KycDocument verified = store.document(A, "f-a", "d1").orElseThrow();
        assertThat(verified.status()).isEqualTo(ReviewStatus.VERIFIED);
        assertThat(verified.reviewedBy()).isEqualTo("admin-1");
        assertThat(verified.reviewedAt()).isEqualTo(LATER);
        assertThat(store.deleteUnverifiedDocument(A, "f-a", "d1")).isFalse();

        assertThat(store.reviewDocument(A, "f-a", "d2", ReviewStatus.REJECTED, "Blurred", "admin-1", LATER)).isTrue();
        assertThat(store.document(A, "f-a", "d2").orElseThrow().rejectReason()).isEqualTo("Blurred");
        assertThat(store.deleteUnverifiedDocument(A, "f-a", "d2")).isTrue();
        assertThat(store.documents(A, "f-a")).extracting(KycDocument::id).containsExactly("d1");
        assertThat(store.reviewDocument(A, "f-a", "missing", ReviewStatus.VERIFIED, null, "admin-1", LATER)).isFalse();
    }

    @Test
    void documentsOfAnotherOrganizationOrFranchiseAreInvisible() {
        store.insertDocument(A, "f-a", doc("d1", KycDocumentType.IDENTITY_PROOF, NOW));

        assertThat(store.documents(B, "f-a")).isEmpty();
        assertThat(store.document(B, "f-a", "d1")).isEmpty();
        assertThat(store.document(A, "f-other", "d1")).isEmpty();
        assertThat(store.countDocuments(B, "f-a")).isZero();
        assertThat(store.deleteUnverifiedDocument(B, "f-a", "d1")).isFalse();
        assertThat(store.reviewDocument(B, "f-a", "d1", ReviewStatus.VERIFIED, null, "admin-b", NOW)).isFalse();
        assertThat(store.document(A, "f-a", "d1").orElseThrow().status()).isEqualTo(ReviewStatus.SUBMITTED);
    }

    @Test
    void theBankAccountIsInsertedOnceUpdatedByVersionAndAnUpdateClearsTheReview() {
        assertThat(store.bankAccount(A, "f-a")).isEmpty();
        assertThat(store.insertBankAccount(A, "f-a", bank("50100012345678"), "owner-a", NOW)).isTrue();
        assertThat(store.insertBankAccount(A, "f-a", bank("999999"), "owner-a", NOW)).isFalse();

        BankAccount first = store.bankAccount(A, "f-a").orElseThrow();
        assertThat(first.accountNumber()).isEqualTo("50100012345678");
        assertThat(first.routingType()).isEqualTo(RoutingType.IFSC);
        assertThat(first.version()).isEqualTo(1L);
        assertThat(first.updatedAt()).isEqualTo(NOW);
        assertThat(first.updatedBy()).isEqualTo("owner-a");
        assertThat(first.status()).isEqualTo(ReviewStatus.SUBMITTED);

        assertThat(store.reviewBankAccount(A, "f-a", ReviewStatus.VERIFIED, null, "admin-1", LATER)).isTrue();
        BankAccount verified = store.bankAccount(A, "f-a").orElseThrow();
        assertThat(verified.status()).isEqualTo(ReviewStatus.VERIFIED);
        assertThat(verified.reviewedBy()).isEqualTo("admin-1");
        assertThat(verified.version()).as("a review keeps the version").isEqualTo(1L);

        assertThat(store.updateBankAccount(A, "f-a", bank("11112222"), 2L, "owner-a", LATER)).as("stale").isFalse();
        assertThat(store.updateBankAccount(A, "f-a", bank("11112222"), 1L, "owner-a", LATER)).isTrue();
        BankAccount second = store.bankAccount(A, "f-a").orElseThrow();
        assertThat(second.accountNumber()).isEqualTo("11112222");
        assertThat(second.version()).isEqualTo(2L);
        assertThat(second.status()).isEqualTo(ReviewStatus.SUBMITTED);
        assertThat(second.reviewedBy()).isNull();
        assertThat(second.reviewedAt()).isNull();
    }

    @Test
    void anIbanOnlyAccountIsStoredAndAnAccountWithNeitherIsRefused() {
        BankAccount iban = new BankAccount("Acme LLC", "AE", "AED", null, null, "AE070331234567890123456", null, null, "dms-p", "letter.pdf",
                ReviewStatus.SUBMITTED, null, null, null, null, null, null);
        assertThat(store.insertBankAccount(A, "f-a", iban, "owner-a", NOW)).isTrue();
        assertThat(store.bankAccount(A, "f-a").orElseThrow().iban()).isEqualTo("AE070331234567890123456");
        assertThat(store.bankAccount(A, "f-a").orElseThrow().routingType()).isNull();

        BankAccount neither = new BankAccount("Acme", "SG", "SGD", null, null, null, null, null, "dms-p", "letter.pdf",
                ReviewStatus.SUBMITTED, null, null, null, null, null, null);
        assertThatThrownBy(() -> store.insertBankAccount(B, "f-b", neither, "owner-b", NOW)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void theBankAccountOfAnotherOrganizationIsInvisibleAndUntouchable() {
        store.insertBankAccount(A, "f-a", bank("50100012345678"), "owner-a", NOW);

        assertThat(store.bankAccount(B, "f-a")).isEmpty();
        assertThat(store.updateBankAccount(B, "f-a", bank("666666"), 1L, "x", NOW)).isFalse();
        assertThat(store.reviewBankAccount(B, "f-a", ReviewStatus.VERIFIED, null, "x", NOW)).isFalse();
        assertThat(store.reviewBankAccount(A, "f-b", ReviewStatus.VERIFIED, null, "x", NOW)).isFalse();
        assertThat(store.bankAccount(A, "f-a").orElseThrow().accountNumber()).isEqualTo("50100012345678");
    }

    @Test
    void theAgreementIsRecordedOnceReplacedByVersionAndKeepsTheDepositWithItsCurrency() {
        assertThat(store.agreement(A, "f-a")).isEmpty();
        assertThat(store.insertAgreement(A, "f-a", agreement("FA-1", new MoneyAmount("INR", new BigDecimal("50000.00"))), "admin-1", NOW)).isTrue();
        assertThat(store.insertAgreement(A, "f-a", agreement("FA-X", null), "admin-1", NOW)).isFalse();

        Agreement first = store.agreement(A, "f-a").orElseThrow();
        assertThat(first.agreementNumber()).isEqualTo("FA-1");
        assertThat(first.signedOn()).isEqualTo(LocalDate.parse("2026-10-01"));
        assertThat(first.endsOn()).isEqualTo(LocalDate.parse("2029-09-30"));
        assertThat(first.renewal()).isEqualTo(AgreementRenewal.AUTO);
        assertThat(first.exclusiveTerritory()).isTrue();
        assertThat(first.securityDeposit()).isEqualTo(new MoneyAmount("INR", new BigDecimal("50000.00")));
        assertThat(first.version()).isEqualTo(1L);
        assertThat(first.recordedBy()).isEqualTo("admin-1");
        assertThat(first.recordedAt()).isEqualTo(NOW);

        assertThat(store.updateAgreement(A, "f-a", agreement("FA-2", null), 5L, "admin-2", LATER)).isFalse();
        assertThat(store.updateAgreement(A, "f-a", agreement("FA-2", new MoneyAmount("KWD", new BigDecimal("1.234"))), 1L, "admin-2", LATER))
                .isTrue();
        Agreement second = store.agreement(A, "f-a").orElseThrow();
        assertThat(second.agreementNumber()).isEqualTo("FA-2");
        assertThat(second.securityDeposit()).isEqualTo(new MoneyAmount("KWD", new BigDecimal("1.234")));
        assertThat(second.version()).isEqualTo(2L);

        assertThat(store.updateAgreement(A, "f-a", agreement("FA-3", null), 2L, "admin-2", LATER)).isTrue();
        assertThat(store.agreement(A, "f-a").orElseThrow().securityDeposit()).isNull();
        assertThat(db.jdbc().queryForObject("select security_deposit_currency from franchise_agreement where franchise_id = 'f-a'",
                new MapSqlParameterSource(), String.class)).as("no currency without an amount").isNull();
        assertThat(store.agreement(B, "f-a")).isEmpty();
        assertThat(store.updateAgreement(B, "f-a", agreement("B", null), 3L, "b", LATER)).isFalse();
    }

    @Test
    void anAgreementEndingBeforeItStartsOrADepositWithoutCurrencyIsRefusedByTheDatabase() {
        assertThatThrownBy(() -> db.jdbc().update("""
                insert into franchise_agreement (franchise_id, tenant_id, agreement_number, signed_on, starts_on, ends_on, renewal,
                    signed_copy_dms_document_id, signed_copy_file_name, version, recorded_at)
                values ('f-a', 'org-a', 'X', date '2026-01-01', date '2026-02-01', date '2026-01-15', 'NONE', 'd', 'f', 1, now())""",
                new MapSqlParameterSource())).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> db.jdbc().update("""
                insert into franchise_agreement (franchise_id, tenant_id, agreement_number, signed_on, starts_on, renewal,
                    security_deposit, signed_copy_dms_document_id, signed_copy_file_name, version, recorded_at)
                values ('f-a', 'org-a', 'X', date '2026-01-01', date '2026-02-01', 'NONE', 10, 'd', 'f', 1, now())""",
                new MapSqlParameterSource())).isInstanceOf(DataIntegrityViolationException.class);
    }
}
