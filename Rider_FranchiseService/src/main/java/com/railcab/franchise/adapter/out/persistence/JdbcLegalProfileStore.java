package com.railcab.franchise.adapter.out.persistence;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.stereotype.Repository;

import com.railcab.franchise.domain.legal.AddressKind;
import com.railcab.franchise.domain.legal.LegalEntityType;
import com.railcab.franchise.domain.legal.LegalProfile;
import com.railcab.franchise.domain.legal.LegalProfile.Address;
import com.railcab.franchise.domain.legal.LegalProfile.TaxId;
import com.railcab.franchise.domain.legal.LegalProfileConstants;
import com.railcab.franchise.domain.legal.LegalProfileStore;
import com.railcab.franchise.domain.legal.TaxIdType;

/**
 * {@link LegalProfileStore} on {@code franchise_legal_profile}, {@code franchise_tax_id} and {@code franchise_address}. Writes join
 * the caller's transaction, so the profile and its ids and addresses change together. Every statement filters on the organization.
 */
@Repository
class JdbcLegalProfileStore implements LegalProfileStore {

    private static final String FRANCHISE = "f";

    private static final RowMapper<TaxId> TAX_ROW = (rs, n) -> new TaxId(TaxIdType.valueOf(rs.getString("tax_type")), rs.getString("tax_value"));

    private static final RowMapper<Address> ADDRESS_ROW = (rs, n) -> new Address(AddressKind.valueOf(rs.getString("kind")),
            rs.getString("line1"), rs.getString("line2"), rs.getString("city"), rs.getString("region"), rs.getString("postal_code"),
            rs.getString("country"));

    private final NamedParameterJdbcTemplate jdbc;

    JdbcLegalProfileStore(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<LegalProfile> find(String tenantId, String franchiseId) {
        MapSqlParameterSource params = key(tenantId, franchiseId);
        List<TaxId> taxIds = jdbc.query("select tax_type, tax_value from franchise_tax_id where tenant_id = :t and franchise_id = :f",
                params, TAX_ROW).stream().sorted(Comparator.comparing(TaxId::type)).toList();
        List<Address> addresses = jdbc.query("""
                select kind, line1, line2, city, region, postal_code, country from franchise_address
                where tenant_id = :t and franchise_id = :f""", params, ADDRESS_ROW)
                .stream().sorted(Comparator.comparing(Address::kind)).toList();
        return jdbc.query("""
                select entity_type, legal_name, trading_name, registration_number, registration_country, tax_registered, version,
                       updated_by, updated_at
                from franchise_legal_profile where tenant_id = :t and franchise_id = :f""", params, (rs, n) -> {
            String entityType = rs.getString("entity_type");
            Timestamp updatedAt = rs.getTimestamp("updated_at");
            return new LegalProfile(entityType == null ? null : LegalEntityType.valueOf(entityType), rs.getString("legal_name"),
                    rs.getString("trading_name"), rs.getString("registration_number"), rs.getString("registration_country"),
                    rs.getBoolean("tax_registered"), taxIds, addresses, rs.getLong("version"),
                    updatedAt == null ? null : updatedAt.toInstant(), rs.getString("updated_by"));
        }).stream().findFirst();
    }

    @Override
    public boolean insert(String tenantId, String franchiseId, LegalProfile profile, String actorUserId, Instant now) {
        int rows = jdbc.update("""
                insert into franchise_legal_profile (franchise_id, tenant_id, entity_type, legal_name, trading_name, registration_number,
                                                     registration_country, tax_registered, version, updated_by, updated_at)
                values (:f, :t, :entityType, :legalName, :tradingName, :registrationNumber, :registrationCountry, :taxRegistered,
                        :version, :by, :at)
                on conflict (tenant_id, franchise_id) do nothing""",
                fields(tenantId, franchiseId, profile, actorUserId, now).addValue("version", LegalProfileConstants.FIRST_VERSION));
        if (rows == 0) {
            return false;
        }
        writeChildren(tenantId, franchiseId, profile);
        return true;
    }

    @Override
    public boolean update(String tenantId, String franchiseId, LegalProfile profile, long expectedVersion, String actorUserId, Instant now) {
        int rows = jdbc.update("""
                update franchise_legal_profile set entity_type = :entityType, legal_name = :legalName, trading_name = :tradingName,
                       registration_number = :registrationNumber, registration_country = :registrationCountry,
                       tax_registered = :taxRegistered, version = version + 1, updated_by = :by, updated_at = :at
                where tenant_id = :t and franchise_id = :f and version = :expected""",
                fields(tenantId, franchiseId, profile, actorUserId, now).addValue("expected", expectedVersion));
        if (rows == 0) {
            return false;
        }
        MapSqlParameterSource params = key(tenantId, franchiseId);
        jdbc.update("delete from franchise_tax_id where tenant_id = :t and franchise_id = :f", params);
        jdbc.update("delete from franchise_address where tenant_id = :t and franchise_id = :f", params);
        writeChildren(tenantId, franchiseId, profile);
        return true;
    }

    private void writeChildren(String tenantId, String franchiseId, LegalProfile profile) {
        if (!profile.taxIds().isEmpty()) {
            jdbc.batchUpdate("""
                    insert into franchise_tax_id (franchise_id, tenant_id, tax_type, tax_value) values (:f, :t, :type, :value)""",
                    profile.taxIds().stream().map(id -> (SqlParameterSource) key(tenantId, franchiseId)
                            .addValue("type", id.type().name()).addValue("value", id.value())).toArray(SqlParameterSource[]::new));
        }
        if (!profile.addresses().isEmpty()) {
            jdbc.batchUpdate("""
                    insert into franchise_address (franchise_id, tenant_id, kind, line1, line2, city, region, postal_code, country)
                    values (:f, :t, :kind, :line1, :line2, :city, :region, :postalCode, :country)""",
                    profile.addresses().stream().map(a -> (SqlParameterSource) key(tenantId, franchiseId)
                            .addValue("kind", a.kind().name()).addValue("line1", a.line1()).addValue("line2", a.line2())
                            .addValue("city", a.city()).addValue("region", a.region()).addValue("postalCode", a.postalCode())
                            .addValue("country", a.country())).toArray(SqlParameterSource[]::new));
        }
    }

    private static MapSqlParameterSource key(String tenantId, String franchiseId) {
        return SqlParams.tenant(tenantId).addValue(FRANCHISE, franchiseId);
    }

    private static MapSqlParameterSource fields(String tenantId, String franchiseId, LegalProfile profile, String actorUserId, Instant now) {
        return key(tenantId, franchiseId)
                .addValue("entityType", profile.entityType() == null ? null : profile.entityType().name())
                .addValue("legalName", profile.legalName()).addValue("tradingName", profile.tradingName())
                .addValue("registrationNumber", profile.registrationNumber())
                .addValue("registrationCountry", profile.registrationCountry())
                .addValue("taxRegistered", profile.taxRegistered()).addValue("by", actorUserId).addValue("at", Timestamp.from(now));
    }
}
