package com.rider.workflowservice.service;

import com.rider.workflowservice.dto.DefinitionProposal;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Optional;

/** Plain JDBC over {@code workflow_definition_proposals} (see workflow-schema.sql). */
@Repository
@RequiredArgsConstructor
public class DefinitionProposalRepository {

    private static final String COLUMNS = "id, process_key, process_name, xml, note, proposed_by, proposed_at, status, "
            + "decided_by, decided_at, decision_note, deployed_version";

    private final JdbcTemplate jdbc;

    private static RowMapper<DefinitionProposal> mapper(boolean withXml) {
        return (rs, row) -> new DefinitionProposal(
                rs.getString("id"), rs.getString("process_key"), rs.getString("process_name"),
                withXml ? rs.getString("xml") : null, rs.getString("note"), rs.getString("proposed_by"),
                toDate(rs.getTimestamp("proposed_at")), rs.getString("status"), rs.getString("decided_by"),
                toDate(rs.getTimestamp("decided_at")), rs.getString("decision_note"),
                (Integer) rs.getObject("deployed_version"));
    }

    private static Date toDate(Timestamp timestamp) {
        return timestamp == null ? null : new Date(timestamp.getTime());
    }

    public void insert(DefinitionProposal p) {
        jdbc.update("INSERT INTO workflow_definition_proposals (" + COLUMNS + ") VALUES (?,?,?,?,?,?,?,?,?,?,?,?)",
                p.id(), p.processKey(), p.processName(), p.xml(), p.note(), p.proposedBy(), new Timestamp(p.proposedAt().getTime()),
                p.status(), p.decidedBy(), p.decidedAt() == null ? null : new Timestamp(p.decidedAt().getTime()),
                p.decisionNote(), p.deployedVersion());
    }

    public Optional<DefinitionProposal> find(String id) {
        return jdbc.query("SELECT " + COLUMNS + " FROM workflow_definition_proposals WHERE id = ?", mapper(true), id)
                .stream().findFirst();
    }

    /** Newest first, without the XML. Either filter may be blank. */
    public List<DefinitionProposal> list(String processKey, String status) {
        StringBuilder sql = new StringBuilder("SELECT " + COLUMNS + " FROM workflow_definition_proposals WHERE 1 = 1");
        List<Object> args = new ArrayList<>();
        if (processKey != null && !processKey.isBlank()) {
            sql.append(" AND process_key = ?");
            args.add(processKey.trim());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        sql.append(" ORDER BY proposed_at DESC, id DESC");
        return jdbc.query(sql.toString(), mapper(false), args.toArray());
    }

    /**
     * Records a decision on a proposal that is still PENDING. Returns false when it was not pending any more (someone
     * else decided first), so two approvers can never both act on it.
     */
    public boolean decide(String id, String status, String decidedBy, String decisionNote, Integer deployedVersion) {
        return jdbc.update("UPDATE workflow_definition_proposals SET status = ?, decided_by = ?, decided_at = ?, "
                        + "decision_note = ?, deployed_version = ? WHERE id = ? AND status = 'PENDING'",
                status, decidedBy, new Timestamp(System.currentTimeMillis()), decisionNote, deployedVersion, id) == 1;
    }
}
