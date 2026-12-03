package com.railcab.ims.security.rbac;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.railcab.ims.audit.AuditRecorder;
import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.BusinessRuleViolationException;
import com.railcab.ims.common.NotFoundException;

/**
 * §5.14 Security, roles & audit (SEC). Builds a real RBAC/SoD/e-signature/break-glass engine, but
 * — given the scale of the rest of this codebase — does NOT retrofit permission checks into the
 * ~15 controllers built across the other modules in earlier phases; those still only require a
 * valid JWT (see {@code security.SecurityConfig}'s class comment), not a specific permission/scope.
 * {@link #checkPermission} is real and callable, just not yet wired as a gate in front of every
 * other endpoint — that retrofit is the natural next step, not done here.
 *
 * <p>Not built: SCIM provisioning (FR-SEC-002), quarterly access recertification (FR-SEC-009),
 * field-level masking on operational screens (FR-SEC-011 — no UI in this backend), and DSAR/
 * erasure pseudonymisation (FR-SEC-012/GDPR-03 — see §12 compliance notes).
 */
@Service
public class RbacService implements RbacServiceUseCase {

    /** FR-SEC-008: break-glass elevation expires after 4 hours. */
    private static final Duration BREAK_GLASS_DURATION = Duration.ofHours(4);

    private final RoleRepository roleRepository;
    private final RoleAssignmentRepository assignmentRepository;
    private final SoDRuleRepository sodRuleRepository;
    private final ElectronicSignatureRepository signatureRepository;
    private final BreakGlassElevationRepository breakGlassRepository;
    private final AuditRecorder auditRecorder;

    public RbacService(RoleRepository roleRepository, RoleAssignmentRepository assignmentRepository,
            SoDRuleRepository sodRuleRepository, ElectronicSignatureRepository signatureRepository,
            BreakGlassElevationRepository breakGlassRepository, AuditRecorder auditRecorder) {
        this.roleRepository = roleRepository;
        this.assignmentRepository = assignmentRepository;
        this.sodRuleRepository = sodRuleRepository;
        this.signatureRepository = signatureRepository;
        this.breakGlassRepository = breakGlassRepository;
        this.auditRecorder = auditRecorder;
    }

    @Override
    public RoleOutput createRole(CreateRoleInput input) {
        if (roleRepository.existsByCodeIgnoreCase(input.code())) {
            throw new BusinessRuleViolationException("SEC-ROLE-CODE", "A role with code '" + input.code() + "' already exists");
        }
        Role role = Role.builder()
                .id(UUID.randomUUID().toString())
                .code(input.code()).name(input.name())
                .permissions(input.permissions()).thresholds(input.thresholds())
                .audit(AuditInfo.createdBy(input.actorId(), Instant.now()))
                .build();
        Role saved = roleRepository.save(role);
        auditRecorder.record("Role", saved.getId(), "CREATE", input.actorId(), null, saved.getCode(), null);
        return new RoleOutput(saved);
    }

    @Override
    public ListRolesOutput listRoles(ListRolesInput input) {
        return new ListRolesOutput(roleRepository.findAll());
    }

    @Override
    public RoleOutput addSoDRule(AddSoDRuleInput input) {
        sodRuleRepository.save(SoDRule.builder()
                .id(UUID.randomUUID().toString())
                .roleCodeA(input.roleCodeA()).roleCodeB(input.roleCodeB())
                .hardBlock(input.hardBlock())
                .build());
        auditRecorder.record("SoDRule", input.roleCodeA() + "/" + input.roleCodeB(), "ADD", input.actorId(), null,
                "hardBlock=" + input.hardBlock(), null);
        return roleRepository.findByCodeIgnoreCase(input.roleCodeA())
                .map(RoleOutput::new)
                .orElseThrow(() -> new NotFoundException("Role " + input.roleCodeA() + " not found"));
    }

    @Override
    public AssignmentOutput assignRole(AssignRoleInput input) {
        Role newRole = roleRepository.findById(input.roleId())
                .orElseThrow(() -> new NotFoundException("Role " + input.roleId() + " not found"));

        // BR-063: conflicting role pairs cannot be held simultaneously without a documented,
        // expiring compensating control.
        List<RoleAssignment> existing = assignmentRepository.findByUserId(input.userId()).stream()
                .filter(a -> a.isCurrentlyEffective(Instant.now()))
                .toList();
        List<SoDRule> rules = sodRuleRepository.findAll();
        for (RoleAssignment existingAssignment : existing) {
            Role existingRole = roleRepository.findById(existingAssignment.getRoleId()).orElse(null);
            if (existingRole == null) {
                continue;
            }
            for (SoDRule rule : rules) {
                if (rule.conflictsWith(existingRole.getCode(), newRole.getCode())) {
                    if (rule.isHardBlock()) {
                        throw new BusinessRuleViolationException("BR-063",
                                "Roles " + existingRole.getCode() + " and " + newRole.getCode()
                                        + " conflict and cannot be held simultaneously");
                    }
                    if (!input.sodOverrideAcknowledged()) {
                        throw new BusinessRuleViolationException("BR-063",
                                "Roles " + existingRole.getCode() + " and " + newRole.getCode()
                                        + " conflict; a documented compensating control must be acknowledged"
                                        + " (sodOverrideAcknowledged=true) to proceed");
                    }
                }
            }
        }

        RoleAssignment assignment = RoleAssignment.builder()
                .id(UUID.randomUUID().toString())
                .userId(input.userId()).roleId(input.roleId())
                .scopeEntityIds(input.scopeEntityIds() == null ? java.util.Set.of() : input.scopeEntityIds())
                .scopeSiteIds(input.scopeSiteIds() == null ? java.util.Set.of() : input.scopeSiteIds())
                .scopeItemCategoryIds(input.scopeItemCategoryIds() == null ? java.util.Set.of() : input.scopeItemCategoryIds())
                .effectiveFrom(input.effectiveFrom() == null ? Instant.now() : input.effectiveFrom())
                .effectiveUntil(input.effectiveUntil())
                .delegatedFromUserId(input.delegatedFromUserId())
                .active(true)
                .audit(AuditInfo.createdBy(input.actorId(), Instant.now()))
                .build();
        RoleAssignment saved = assignmentRepository.save(assignment);
        auditRecorder.record("RoleAssignment", saved.getId(), "ASSIGN", input.actorId(), null,
                input.userId() + " <- " + newRole.getCode(), null);
        return new AssignmentOutput(saved);
    }

    @Override
    public AssignmentOutput revokeAssignment(RevokeAssignmentInput input) {
        RoleAssignment assignment = assignmentRepository.findById(input.assignmentId())
                .orElseThrow(() -> new NotFoundException("Role assignment " + input.assignmentId() + " not found"));
        RoleAssignment updated = assignment.toBuilder()
                .active(false)
                .version(assignment.getVersion() + 1)
                .audit(assignment.getAudit().touchedBy(input.actorId(), Instant.now()))
                .build();
        RoleAssignment saved = assignmentRepository.save(updated);
        auditRecorder.record("RoleAssignment", saved.getId(), "REVOKE", input.actorId(), "active", "revoked", null);
        return new AssignmentOutput(saved);
    }

    @Override
    public CheckPermissionOutput checkPermission(CheckPermissionInput input) {
        List<RoleAssignment> assignments = assignmentRepository.findByUserId(input.userId()).stream()
                .filter(a -> a.isCurrentlyEffective(Instant.now()))
                .filter(a -> a.coversEntity(input.entityId()) && a.coversSite(input.siteId()))
                .toList();

        BigDecimal bestThreshold = null;
        boolean hasPermission = false;
        for (RoleAssignment assignment : assignments) {
            Role role = roleRepository.findById(assignment.getRoleId()).orElse(null);
            if (role == null || !role.has(input.permission())) {
                continue;
            }
            hasPermission = true;
            BigDecimal threshold = role.getThresholds().get(input.permission());
            if (threshold == null) {
                // No threshold recorded for this role/permission = unlimited.
                bestThreshold = null;
                break;
            }
            if (bestThreshold == null || threshold.compareTo(bestThreshold) > 0) {
                bestThreshold = threshold;
            }
        }

        if (!hasPermission) {
            return new CheckPermissionOutput(false, false, "No effective role assignment grants " + input.permission());
        }
        if (input.amount() != null && bestThreshold != null && input.amount().compareTo(bestThreshold) > 0) {
            return new CheckPermissionOutput(true, true,
                    "Amount " + input.amount() + " exceeds threshold " + bestThreshold + "; routes to approval");
        }
        return new CheckPermissionOutput(true, false, null);
    }

    @Override
    public SignatureOutput sign(SignInput input) {
        Instant now = Instant.now();
        String hash = hash(input.actorId(), input.printedName(), input.actionMeaning(), input.subjectType(),
                input.subjectId(), now.toString());
        ElectronicSignature signature = ElectronicSignature.builder()
                .id(UUID.randomUUID().toString())
                .actorId(input.actorId()).printedName(input.printedName()).actionMeaning(input.actionMeaning())
                .subjectType(input.subjectType()).subjectId(input.subjectId())
                .signedAt(now).recordHash(hash)
                .build();
        return new SignatureOutput(signatureRepository.append(signature));
    }

    private String hash(String... parts) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(String.join("|", parts).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    @Override
    public BreakGlassOutput grantBreakGlass(GrantBreakGlassInput input) {
        if (!StringUtils.hasText(input.justification())) {
            throw new BusinessRuleViolationException("FR-SEC-008", "Break-glass elevation requires a justification");
        }
        Instant now = Instant.now();
        BreakGlassElevation elevation = BreakGlassElevation.builder()
                .id(UUID.randomUUID().toString())
                .actorId(input.actorId()).permission(input.permission()).justification(input.justification())
                .grantedAt(now).expiresAt(now.plus(BREAK_GLASS_DURATION))
                .build();
        BreakGlassElevation saved = breakGlassRepository.save(elevation);
        // FR-SEC-008: immediate alert to the CISO channel — no real alerting channel exists yet
        // (INT module); this is where that notification would be triggered.
        auditRecorder.record("BreakGlassElevation", saved.getId(), "GRANT", input.actorId(), null,
                input.permission().name(), input.justification());
        return new BreakGlassOutput(saved);
    }

    @Override
    public BreakGlassOutput reviewBreakGlass(ReviewBreakGlassInput input) {
        BreakGlassElevation elevation = breakGlassRepository.findById(input.elevationId())
                .orElseThrow(() -> new NotFoundException("Break-glass elevation " + input.elevationId() + " not found"));
        BreakGlassElevation updated = elevation.toBuilder()
                .reviewedBy(input.reviewerId()).reviewedAt(Instant.now()).reviewNotes(input.notes())
                .build();
        BreakGlassElevation saved = breakGlassRepository.save(updated);
        auditRecorder.record("BreakGlassElevation", saved.getId(), "REVIEW", input.reviewerId(), null, null, input.notes());
        return new BreakGlassOutput(saved);
    }
}
