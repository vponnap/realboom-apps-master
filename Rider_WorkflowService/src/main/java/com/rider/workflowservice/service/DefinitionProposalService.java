package com.rider.workflowservice.service;

import com.rider.workflowservice.dto.DefinitionProposal;
import com.rider.workflowservice.dto.DefinitionValidationResult;
import com.rider.workflowservice.dto.ProcessDefinitionSummary;
import com.rider.workflowservice.exception.ForbiddenException;
import com.rider.workflowservice.exception.NotFoundException;
import com.rider.workflowservice.exception.WorkflowException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.List;
import java.util.UUID;

/**
 * Changes to a workflow that need a second person: one proposes (the XML is checked first, so only a change that
 * could be deployed is ever put forward), a different person approves and it is deployed as proposed, with both
 * recorded on the version. A change can be rejected with a reason, or withdrawn by its proposer. A decision is
 * recorded only while the proposal is still pending, so two people can never both act on it.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DefinitionProposalService {

    public static final String PENDING = "PENDING";
    public static final String APPROVED = "APPROVED";
    public static final String REJECTED = "REJECTED";
    public static final String WITHDRAWN = "WITHDRAWN";

    private final DefinitionProposalRepository repository;
    private final ProcessDefinitionService definitions;

    @Value("${workflow.definitions.allow-self-approval:false}")
    private boolean allowSelfApproval;

    public DefinitionProposal propose(String xml, String note, String by) {
        DefinitionValidationResult check = definitions.validate(xml);
        if (!check.valid()) {
            throw new WorkflowException(String.join(" ", check.errors()));
        }
        DefinitionProposal proposal = new DefinitionProposal(UUID.randomUUID().toString(), check.key(), check.name(), xml,
                note == null || note.isBlank() ? null : note.trim(), by, new Date(), PENDING, null, null, null, null);
        repository.insert(proposal);
        log.info("workflow.definition.proposed by={} key={} proposalId={}", by, check.key(), proposal.id());
        return withoutXml(proposal);
    }

    public List<DefinitionProposal> list(String processKey, String status) {
        return repository.list(processKey, status);
    }

    /** One proposal with its XML, for looking at before deciding. */
    public DefinitionProposal get(String id) {
        return repository.find(id).orElseThrow(() -> new NotFoundException("Proposal not found: " + id));
    }

    /** Deploys the proposed change, as approved by {@code approver}, who must not be its proposer. */
    public ProcessDefinitionSummary approve(String id, String approver) {
        DefinitionProposal proposal = get(id);
        requirePending(proposal);
        if (!allowSelfApproval && proposal.proposedBy().equals(approver)) {
            throw new ForbiddenException("A change must be approved by someone other than the person who proposed it.");
        }
        // Deploys with the proposer as the author and this person as the approver; checked again, because the world
        // (for example the users a step names) may have changed since it was proposed.
        ProcessDefinitionSummary deployed = definitions.deploy(proposal.xml(), proposal.proposedBy(), proposal.note(), approver);
        if (!repository.decide(id, APPROVED, approver, null, deployed.version())) {
            // Someone decided first. The deploy above is of identical content, which Flowable ignores if it is already there.
            throw new WorkflowException("This proposal was already decided by someone else.");
        }
        log.info("workflow.definition.approved by={} proposalId={} key={} version={}", approver, id, proposal.processKey(), deployed.version());
        return deployed;
    }

    public void reject(String id, String by, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new WorkflowException("Say why the change is rejected.");
        }
        DefinitionProposal proposal = get(id);
        requirePending(proposal);
        if (!repository.decide(id, REJECTED, by, reason.trim(), null)) {
            throw new WorkflowException("This proposal was already decided by someone else.");
        }
        log.info("workflow.definition.rejected by={} proposalId={} key={}", by, id, proposal.processKey());
    }

    /** The proposer takes their change back. */
    public void withdraw(String id, String by) {
        DefinitionProposal proposal = get(id);
        requirePending(proposal);
        if (!proposal.proposedBy().equals(by)) {
            throw new ForbiddenException("Only the person who proposed a change can withdraw it.");
        }
        if (!repository.decide(id, WITHDRAWN, by, null, null)) {
            throw new WorkflowException("This proposal was already decided by someone else.");
        }
    }

    private static void requirePending(DefinitionProposal proposal) {
        if (!PENDING.equals(proposal.status())) {
            throw new WorkflowException("This proposal is already " + proposal.status().toLowerCase() + ".");
        }
    }

    private static DefinitionProposal withoutXml(DefinitionProposal p) {
        return new DefinitionProposal(p.id(), p.processKey(), p.processName(), null, p.note(), p.proposedBy(), p.proposedAt(),
                p.status(), p.decidedBy(), p.decidedAt(), p.decisionNote(), p.deployedVersion());
    }
}
