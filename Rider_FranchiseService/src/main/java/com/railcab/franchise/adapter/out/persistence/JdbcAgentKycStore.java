package com.railcab.franchise.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.railcab.franchise.domain.FranchiseConstants;
import com.railcab.franchise.domain.onboarding.AgentKycStore;
import com.railcab.franchise.domain.onboarding.KycDocument;
import com.railcab.franchise.domain.onboarding.KycDocumentType;
import com.railcab.franchise.domain.onboarding.ReviewStatus;

/** {@link AgentKycStore} on {@code franchise_agent_kyc_document} (V24). Every statement filters on the organization. */
@Repository
class JdbcAgentKycStore implements AgentKycStore {

    private static final String SELECT = """
            select id, doc_type, doc_number, dms_document_id, file_name, content_type, status, reject_reason, submitted_by, submitted_at,
                   reviewed_by, reviewed_at
            from franchise_agent_kyc_document where tenant_id = :t and member_id = :m""";

    private static final RowMapper<KycDocument> ROW = (rs, n) -> new KycDocument(rs.getString("id"),
            KycDocumentType.valueOf(rs.getString("doc_type")), rs.getString("doc_number"), rs.getString("dms_document_id"),
            rs.getString("file_name"), rs.getString("content_type"), ReviewStatus.valueOf(rs.getString("status")),
            rs.getString("reject_reason"), rs.getString("submitted_by"), instant(rs, "submitted_at"), rs.getString("reviewed_by"),
            instant(rs, "reviewed_at"));

    private final NamedParameterJdbcTemplate jdbc;

    JdbcAgentKycStore(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean memberInFranchise(String tenantId, String franchiseId, String memberId) {
        Integer found = jdbc.queryForObject("""
                select count(*) from franchise_member
                where tenant_id = :t and franchise_id = :f and id = :m and status = :active and member_type = :agent""",
                SqlParams.tenant(tenantId).addValue("f", franchiseId).addValue("m", memberId)
                        .addValue("active", FranchiseConstants.MEMBER_ACTIVE).addValue("agent", FranchiseConstants.MEMBER_TYPE_AGENT),
                Integer.class);
        return found != null && found > 0;
    }

    @Override
    public List<KycDocument> documents(String tenantId, String memberId) {
        return jdbc.query(SELECT + " order by submitted_at, id", key(tenantId, memberId), ROW);
    }

    @Override
    public int countDocuments(String tenantId, String memberId) {
        Integer count = jdbc.queryForObject("select count(*) from franchise_agent_kyc_document where tenant_id = :t and member_id = :m",
                key(tenantId, memberId), Integer.class);
        return count == null ? 0 : count;
    }

    @Override
    public void insert(String tenantId, String franchiseId, String memberId, KycDocument d) {
        jdbc.update("""
                insert into franchise_agent_kyc_document (id, tenant_id, franchise_id, member_id, doc_type, doc_number, dms_document_id,
                                                          file_name, content_type, status, submitted_by, submitted_at)
                values (:id, :t, :f, :m, :type, :number, :dms, :fileName, :contentType, :status, :by, :at)""",
                key(tenantId, memberId).addValue("id", d.id()).addValue("f", franchiseId).addValue("type", d.type().name())
                        .addValue("number", d.number()).addValue("dms", d.dmsDocumentId()).addValue("fileName", d.fileName())
                        .addValue("contentType", d.contentType()).addValue("status", d.status().name()).addValue("by", d.submittedBy())
                        .addValue("at", Timestamp.from(d.submittedAt())));
    }

    @Override
    public Optional<KycDocument> document(String tenantId, String memberId, String documentId) {
        return jdbc.query(SELECT + " and id = :id", key(tenantId, memberId).addValue("id", documentId), ROW).stream().findFirst();
    }

    @Override
    public boolean review(String tenantId, String memberId, String documentId, ReviewStatus status, String reason, String actorUserId,
                          Instant now) {
        return jdbc.update("""
                update franchise_agent_kyc_document set status = :status, reject_reason = :reason, reviewed_by = :by, reviewed_at = :at
                where tenant_id = :t and member_id = :m and id = :id""",
                key(tenantId, memberId).addValue("id", documentId).addValue("status", status.name()).addValue("reason", reason)
                        .addValue("by", actorUserId).addValue("at", Timestamp.from(now))) > 0;
    }

    @Override
    public Summary summaryOfUser(String tenantId, String userId) {
        List<String[]> rows = jdbc.query("""
                select d.doc_type, d.status from franchise_agent_kyc_document d
                  join franchise_member m on m.id = d.member_id
                where d.tenant_id = :t and m.tenant_id = :t and m.user_id = :u and m.status = :active""",
                SqlParams.tenant(tenantId).addValue("u", userId).addValue("active", FranchiseConstants.MEMBER_ACTIVE),
                (rs, n) -> new String[] {rs.getString("doc_type"), rs.getString("status")});
        boolean identityVerified = rows.stream().anyMatch(r -> KycDocumentType.IDENTITY_PROOF.name().equals(r[0])
                && ReviewStatus.VERIFIED.name().equals(r[1]));
        return new Summary(!rows.isEmpty(), identityVerified);
    }

    private static MapSqlParameterSource key(String tenantId, String memberId) {
        return SqlParams.tenant(tenantId).addValue("m", memberId);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
