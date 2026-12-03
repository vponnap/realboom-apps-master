package com.railcab.franchise.application;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.railcab.franchise.config.FranchiseHierarchyProperties;
import com.railcab.franchise.domain.FranchiseConstants;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.FranchiseStore;

/**
 * Which franchises sit under which. A franchise has at most one parent; the chain may not loop and may not be deeper than the configured
 * number of levels. Everything is limited to one organization. When {@code franchise.hierarchy.owner-sees-descendants} is on, the owner of
 * a franchise also gets the franchises below it in their token claims.
 */
@Service
public class FranchiseHierarchyService {

    /** The hierarchy around one franchise. */
    public record Hierarchy(String franchiseId, String parentFranchiseId, List<String> childFranchiseIds, List<String> descendantFranchiseIds) {
    }

    private final FranchiseStore franchises;
    private final TransactionTemplate transaction;
    private final FranchiseHierarchyProperties properties;

    public FranchiseHierarchyService(FranchiseStore franchises, TransactionTemplate transaction, FranchiseHierarchyProperties properties) {
        this.franchises = franchises;
        this.transaction = transaction;
        this.properties = properties;
    }

    /** Whether an owner's token claims also carry the franchises below theirs. */
    public boolean ownerSeesDescendants() {
        return properties.ownerSeesDescendants();
    }

    /** The franchise's parent, children and every franchise below it. */
    public Hierarchy hierarchy(String tenantId, String franchiseId) {
        requireFranchise(tenantId, franchiseId);
        return read(tenantId, franchiseId);
    }

    /**
     * Puts a franchise under another, or at the top when {@code parentFranchiseId} is blank. The parent must be an active franchise of the
     * organization, not the franchise itself or one below it, and the chain may not get deeper than the configured depth.
     */
    public Hierarchy setParent(String tenantId, String actor, String franchiseId, String parentFranchiseId) {
        String parent = parentFranchiseId == null || parentFranchiseId.isBlank() ? null : parentFranchiseId.trim();
        transaction.executeWithoutResult(tx -> {
            FranchiseView franchise = franchises.findAnyStatusForUpdate(tenantId, franchiseId)
                    .orElseThrow(() -> FranchiseException.notFound("Franchise not found: " + franchiseId));
            if (parent != null) {
                validateParent(tenantId, franchise.unitId(), parent);
            }
            franchises.setParent(tenantId, franchise.unitId(), parent);
        });
        return read(tenantId, franchiseId);
    }

    /**
     * The franchises an owner's claim should carry: the ones they own plus, when the setting is on, every active franchise below them.
     * Only the owner's own list is extended, never an agent's, and the result is capped.
     */
    public List<String> withDescendants(String tenantId, List<String> owned) {
        if (!properties.ownerSeesDescendants() || owned == null || owned.isEmpty()) {
            return owned == null ? List.of() : owned;
        }
        Set<String> all = new LinkedHashSet<>(owned);
        for (String id : owned) {
            all.addAll(franchises.descendantIds(tenantId, id));
        }
        List<String> sorted = new ArrayList<>(all);
        java.util.Collections.sort(sorted);
        return sorted.size() <= properties.maxClaimIds() ? sorted : List.copyOf(sorted.subList(0, properties.maxClaimIds()));
    }

    private void validateParent(String tenantId, String franchiseId, String parentId) {
        if (parentId.equals(franchiseId)) {
            throw FranchiseException.invalid("A franchise cannot be its own parent");
        }
        FranchiseView parent = franchises.findAnyStatus(tenantId, parentId)
                .orElseThrow(() -> FranchiseException.notFound("Parent franchise not found: " + parentId));
        if (!FranchiseConstants.STATUS_ACTIVE.equals(parent.status())) {
            throw FranchiseException.conflict("The parent franchise must be active");
        }
        if (franchises.descendantIds(tenantId, franchiseId).contains(parentId)) {
            throw FranchiseException.conflict("A franchise cannot be put under one of its own sub-franchises");
        }
        int levelsAbove = ancestorCount(tenantId, parentId) + 1;
        int levelsBelow = height(tenantId, franchiseId);
        if (levelsAbove + 1 + levelsBelow > properties.maxDepth()) {
            throw FranchiseException.conflict("The hierarchy may have at most " + properties.maxDepth() + " levels");
        }
    }

    /** How many franchises sit above this one. */
    private int ancestorCount(String tenantId, String franchiseId) {
        int count = 0;
        String current = franchiseId;
        while (count <= properties.maxDepth()) {
            var parent = franchises.parentOf(tenantId, current);
            if (parent.isEmpty()) {
                return count;
            }
            current = parent.get();
            count++;
        }
        return count;
    }

    /** How many levels sit below this franchise (0 when it has no children). */
    private int height(String tenantId, String franchiseId) {
        int levels = 0;
        List<String> level = franchises.childrenOf(tenantId, franchiseId);
        while (!level.isEmpty() && levels <= properties.maxDepth()) {
            levels++;
            List<String> next = new ArrayList<>();
            for (String id : level) {
                next.addAll(franchises.childrenOf(tenantId, id));
            }
            level = next;
        }
        return levels;
    }

    private Hierarchy read(String tenantId, String franchiseId) {
        return new Hierarchy(franchiseId, franchises.parentOf(tenantId, franchiseId).orElse(null), franchises.childrenOf(tenantId, franchiseId),
                franchises.descendantIds(tenantId, franchiseId));
    }

    private void requireFranchise(String tenantId, String franchiseId) {
        franchises.findAnyStatus(tenantId, franchiseId).orElseThrow(() -> FranchiseException.notFound("Franchise not found: " + franchiseId));
    }
}
