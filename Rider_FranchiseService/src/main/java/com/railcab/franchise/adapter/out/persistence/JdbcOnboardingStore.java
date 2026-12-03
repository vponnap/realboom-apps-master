package com.railcab.franchise.adapter.out.persistence;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.railcab.franchise.domain.onboarding.ActivationState;
import com.railcab.franchise.domain.onboarding.Agreement;
import com.railcab.franchise.domain.onboarding.AgreementRenewal;
import com.railcab.franchise.domain.onboarding.BankAccount;
import com.railcab.franchise.domain.onboarding.KycDocument;
import com.railcab.franchise.domain.onboarding.KycDocumentType;
import com.railcab.franchise.domain.onboarding.MoneyAmount;
import com.railcab.franchise.domain.onboarding.OnboardingConstants;
import com.railcab.franchise.domain.onboarding.OnboardingStatus;
import com.railcab.franchise.domain.onboarding.OnboardingStore;
import com.railcab.franchise.domain.onboarding.ReviewStatus;
import com.railcab.franchise.domain.onboarding.RoutingType;

/**
 * {@link OnboardingStore} on the onboarding columns of {@code franchise} and on {@code franchise_kyc_document},
 * {@code franchise_bank_account} and {@code franchise_agreement} (V16). Writes join the caller's transaction. Every statement filters
 * on the organization.
 */
@Repository
class JdbcOnboardingStore implements OnboardingStore {

    private static final String FRANCHISE = "f";
    private static final String DEPOSIT_CURRENCY = "depositCur";

    private static final RowMapper<KycDocument> DOCUMENT_ROW = (rs, n) -> new KycDocument(rs.getString("id"),
            KycDocumentType.valueOf(rs.getString("doc_type")), rs.getString("doc_number"), rs.getString("dms_document_id"),
            rs.getString("file_name"), rs.getString("content_type"), ReviewStatus.valueOf(rs.getString("status")),
            rs.getString("reject_reason"), rs.getString("submitted_by"), instant(rs, "submitted_at"), rs.getString("reviewed_by"),
            instant(rs, "reviewed_at"));

    private static final RowMapper<BankAccount> BANK_ROW = (rs, n) -> {
        String routingType = rs.getString("routing_type");
        return new BankAccount(rs.getString("holder_name"), rs.getString("country"), rs.getString("currency"), rs.getString("bank_name"),
                rs.getString("account_number"), rs.getString("iban"), rs.getString("routing_code"),
                routingType == null ? null : RoutingType.valueOf(routingType), rs.getString("proof_dms_document_id"),
                rs.getString("proof_file_name"), ReviewStatus.valueOf(rs.getString("status")), rs.getString("reject_reason"),
                rs.getString("reviewed_by"), instant(rs, "reviewed_at"), rs.getLong("version"), instant(rs, "updated_at"),
                rs.getString("updated_by"));
    };

    private static final RowMapper<Agreement> AGREEMENT_ROW = (rs, n) -> {
        BigDecimal deposit = rs.getBigDecimal("security_deposit");
        String depositCurrency = rs.getString("security_deposit_currency");
        return new Agreement(rs.getString("agreement_number"), date(rs, "signed_on"), date(rs, "starts_on"), date(rs, "ends_on"),
                AgreementRenewal.valueOf(rs.getString("renewal")), rs.getBoolean("exclusive_territory"),
                deposit == null ? null : new MoneyAmount(depositCurrency, inCurrencyScale(deposit, depositCurrency)),
                rs.getString("signed_copy_dms_document_id"),
                rs.getString("signed_copy_file_name"), rs.getLong("version"), rs.getString("recorded_by"), instant(rs, "recorded_at"));
    };

    private final NamedParameterJdbcTemplate jdbc;

    JdbcOnboardingStore(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ---- activation -----------------------------------------------------------------------------------------------------

    @Override
    public Optional<ActivationState> activation(String tenantId, String franchiseId) {
        return jdbc.query("""
                select onboarding_status, activated_at, activated_by from franchise where tenant_id = :t and id = :f""",
                key(tenantId, franchiseId), (rs, n) -> new ActivationState(OnboardingStatus.valueOf(rs.getString("onboarding_status")),
                        instant(rs, "activated_at"), rs.getString("activated_by"))).stream().findFirst();
    }

    @Override
    public boolean activate(String tenantId, String franchiseId, String actorUserId, Instant now) {
        return jdbc.update("""
                update franchise set onboarding_status = :onboarded, activated_at = :at, activated_by = :by, version = version + 1
                where tenant_id = :t and id = :f and onboarding_status = :onboarding""",
                key(tenantId, franchiseId).addValue("onboarded", OnboardingStatus.ONBOARDED.name())
                        .addValue("onboarding", OnboardingStatus.ONBOARDING.name()).addValue("at", Timestamp.from(now))
                        .addValue("by", actorUserId)) > 0;
    }

    // ---- KYC documents --------------------------------------------------------------------------------------------------

    private static final String SELECT_DOCUMENT = """
            select id, doc_type, doc_number, dms_document_id, file_name, content_type, status, reject_reason, submitted_by, submitted_at,
                   reviewed_by, reviewed_at
            from franchise_kyc_document where tenant_id = :t and franchise_id = :f""";

    @Override
    public List<KycDocument> documents(String tenantId, String franchiseId) {
        return jdbc.query(SELECT_DOCUMENT + " order by submitted_at, id", key(tenantId, franchiseId), DOCUMENT_ROW);
    }

    @Override
    public Optional<KycDocument> document(String tenantId, String franchiseId, String documentId) {
        return jdbc.query(SELECT_DOCUMENT + " and id = :id", key(tenantId, franchiseId).addValue("id", documentId), DOCUMENT_ROW)
                .stream().findFirst();
    }

    @Override
    public int countDocuments(String tenantId, String franchiseId) {
        Integer count = jdbc.queryForObject("select count(*) from franchise_kyc_document where tenant_id = :t and franchise_id = :f",
                key(tenantId, franchiseId), Integer.class);
        return count == null ? 0 : count;
    }

    @Override
    public void insertDocument(String tenantId, String franchiseId, KycDocument d) {
        jdbc.update("""
                insert into franchise_kyc_document (id, franchise_id, tenant_id, doc_type, doc_number, dms_document_id, file_name,
                                                    content_type, status, submitted_by, submitted_at)
                values (:id, :f, :t, :type, :number, :dms, :fileName, :contentType, :status, :by, :at)""",
                key(tenantId, franchiseId).addValue("id", d.id()).addValue("type", d.type().name()).addValue("number", d.number())
                        .addValue("dms", d.dmsDocumentId()).addValue("fileName", d.fileName()).addValue("contentType", d.contentType())
                        .addValue("status", d.status().name()).addValue("by", d.submittedBy()).addValue("at", Timestamp.from(d.submittedAt())));
    }

    @Override
    public boolean deleteUnverifiedDocument(String tenantId, String franchiseId, String documentId) {
        return jdbc.update("""
                delete from franchise_kyc_document where tenant_id = :t and franchise_id = :f and id = :id and status <> :verified""",
                key(tenantId, franchiseId).addValue("id", documentId).addValue("verified", ReviewStatus.VERIFIED.name())) > 0;
    }

    @Override
    public boolean reviewDocument(String tenantId, String franchiseId, String documentId, ReviewStatus status, String reason,
                                  String actorUserId, Instant now) {
        return jdbc.update("""
                update franchise_kyc_document set status = :status, reject_reason = :reason, reviewed_by = :by, reviewed_at = :at
                where tenant_id = :t and franchise_id = :f and id = :id""",
                review(key(tenantId, franchiseId), status, reason, actorUserId, now).addValue("id", documentId)) > 0;
    }

    // ---- bank account ---------------------------------------------------------------------------------------------------

    @Override
    public Optional<BankAccount> bankAccount(String tenantId, String franchiseId) {
        return jdbc.query("""
                select holder_name, country, currency, bank_name, account_number, iban, routing_code, routing_type, proof_dms_document_id,
                       proof_file_name, status, reject_reason, reviewed_by, reviewed_at, version, updated_by, updated_at
                from franchise_bank_account where tenant_id = :t and franchise_id = :f""", key(tenantId, franchiseId), BANK_ROW)
                .stream().findFirst();
    }

    @Override
    public boolean insertBankAccount(String tenantId, String franchiseId, BankAccount account, String actorUserId, Instant now) {
        return jdbc.update("""
                insert into franchise_bank_account (franchise_id, tenant_id, holder_name, country, currency, bank_name, account_number, iban,
                                                    routing_code, routing_type, proof_dms_document_id, proof_file_name, status, version,
                                                    updated_by, updated_at)
                values (:f, :t, :holder, :country, :currency, :bank, :account, :iban, :routing, :routingType, :proof, :proofName, :status,
                        :version, :by, :at)
                on conflict (tenant_id, franchise_id) do nothing""",
                bankFields(tenantId, franchiseId, account, actorUserId, now).addValue("version", OnboardingConstants.FIRST_VERSION)) > 0;
    }

    @Override
    public boolean updateBankAccount(String tenantId, String franchiseId, BankAccount account, long expectedVersion, String actorUserId,
                                     Instant now) {
        return jdbc.update("""
                update franchise_bank_account set holder_name = :holder, country = :country, currency = :currency, bank_name = :bank,
                       account_number = :account, iban = :iban, routing_code = :routing, routing_type = :routingType,
                       proof_dms_document_id = :proof, proof_file_name = :proofName, status = :status, reject_reason = null,
                       reviewed_by = null, reviewed_at = null, version = version + 1, updated_by = :by, updated_at = :at
                where tenant_id = :t and franchise_id = :f and version = :expected""",
                bankFields(tenantId, franchiseId, account, actorUserId, now).addValue("expected", expectedVersion)) > 0;
    }

    @Override
    public boolean reviewBankAccount(String tenantId, String franchiseId, ReviewStatus status, String reason, String actorUserId, Instant now) {
        return jdbc.update("""
                update franchise_bank_account set status = :status, reject_reason = :reason, reviewed_by = :by, reviewed_at = :at
                where tenant_id = :t and franchise_id = :f""", review(key(tenantId, franchiseId), status, reason, actorUserId, now)) > 0;
    }

    // ---- agreement ------------------------------------------------------------------------------------------------------

    @Override
    public Optional<Agreement> agreement(String tenantId, String franchiseId) {
        return jdbc.query("""
                select agreement_number, signed_on, starts_on, ends_on, renewal, exclusive_territory, security_deposit,
                       security_deposit_currency, signed_copy_dms_document_id, signed_copy_file_name, version, recorded_by, recorded_at
                from franchise_agreement where tenant_id = :t and franchise_id = :f""", key(tenantId, franchiseId), AGREEMENT_ROW)
                .stream().findFirst();
    }

    @Override
    public boolean insertAgreement(String tenantId, String franchiseId, Agreement agreement, String actorUserId, Instant now) {
        return jdbc.update("""
                insert into franchise_agreement (franchise_id, tenant_id, agreement_number, signed_on, starts_on, ends_on, renewal,
                                                 exclusive_territory, security_deposit, security_deposit_currency,
                                                 signed_copy_dms_document_id, signed_copy_file_name, version, recorded_by, recorded_at)
                values (:f, :t, :number, :signedOn, :startsOn, :endsOn, :renewal, :exclusive, :deposit, :depositCur, :copy, :copyName,
                        :version, :by, :at)
                on conflict (tenant_id, franchise_id) do nothing""",
                agreementFields(tenantId, franchiseId, agreement, actorUserId, now).addValue("version", OnboardingConstants.FIRST_VERSION)) > 0;
    }

    @Override
    public boolean updateAgreement(String tenantId, String franchiseId, Agreement agreement, long expectedVersion, String actorUserId,
                                   Instant now) {
        return jdbc.update("""
                update franchise_agreement set agreement_number = :number, signed_on = :signedOn, starts_on = :startsOn, ends_on = :endsOn,
                       renewal = :renewal, exclusive_territory = :exclusive, security_deposit = :deposit,
                       security_deposit_currency = :depositCur, signed_copy_dms_document_id = :copy, signed_copy_file_name = :copyName,
                       version = version + 1, recorded_by = :by, recorded_at = :at
                where tenant_id = :t and franchise_id = :f and version = :expected""",
                agreementFields(tenantId, franchiseId, agreement, actorUserId, now).addValue("expected", expectedVersion)) > 0;
    }

    // ---- parameters and columns -----------------------------------------------------------------------------------------

    private static MapSqlParameterSource key(String tenantId, String franchiseId) {
        return SqlParams.tenant(tenantId).addValue(FRANCHISE, franchiseId);
    }

    private static MapSqlParameterSource review(MapSqlParameterSource params, ReviewStatus status, String reason, String actorUserId,
                                                Instant now) {
        return params.addValue("status", status.name()).addValue("reason", reason).addValue("by", actorUserId)
                .addValue("at", Timestamp.from(now));
    }

    private static MapSqlParameterSource bankFields(String tenantId, String franchiseId, BankAccount a, String actorUserId, Instant now) {
        return key(tenantId, franchiseId).addValue("holder", a.holderName()).addValue("country", a.country())
                .addValue("currency", a.currency()).addValue("bank", a.bankName()).addValue("account", a.accountNumber())
                .addValue("iban", a.iban()).addValue("routing", a.routingCode())
                .addValue("routingType", a.routingType() == null ? null : a.routingType().name())
                .addValue("proof", a.proofDmsDocumentId()).addValue("proofName", a.proofFileName())
                .addValue("status", ReviewStatus.SUBMITTED.name()).addValue("by", actorUserId).addValue("at", Timestamp.from(now));
    }

    private static MapSqlParameterSource agreementFields(String tenantId, String franchiseId, Agreement a, String actorUserId, Instant now) {
        BigDecimal deposit = a.securityDeposit() == null ? null : a.securityDeposit().value();
        String currency = a.securityDeposit() == null ? null : a.securityDeposit().code();
        return key(tenantId, franchiseId).addValue("number", a.agreementNumber()).addValue("signedOn", sqlDate(a.signedOn()))
                .addValue("startsOn", sqlDate(a.startsOn())).addValue("endsOn", sqlDate(a.endsOn()))
                .addValue("renewal", a.renewal().name()).addValue("exclusive", a.exclusiveTerritory()).addValue("deposit", deposit)
                .addValue(DEPOSIT_CURRENCY, AmountCurrencySql.of(deposit, currency)).addValue("copy", a.signedCopyDmsDocumentId())
                .addValue("copyName", a.signedCopyFileName()).addValue("by", actorUserId).addValue("at", Timestamp.from(now));
    }

    /**
     * The stored amount (three decimals in the column) with as many decimals as its currency has; the service never stores more than
     * that, so only trailing zeros are dropped.
     */
    private static BigDecimal inCurrencyScale(BigDecimal amount, String currency) {
        int digits = java.util.Currency.getInstance(currency).getDefaultFractionDigits();
        return digits < 0 ? amount : amount.setScale(digits, java.math.RoundingMode.UNNECESSARY);
    }

    private static Date sqlDate(LocalDate date) {
        return date == null ? null : Date.valueOf(date);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private static LocalDate date(ResultSet rs, String column) throws SQLException {
        Date value = rs.getDate(column);
        return value == null ? null : value.toLocalDate();
    }
}
