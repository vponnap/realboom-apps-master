package com.matrimonial.api.service.sales;

import com.matrimonial.api.domain.sales.MatrimonySaleEnums.OperatorType;
import com.matrimonial.api.service.identity.OperatingModelClient;
import com.matrimonial.api.service.identity.UamIdentityConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Decides who operates a matrimony sale (docs/OPERATING_MODEL_DESIGN.md, sections 4 and 10). The only place matrimony sales
 * branch on the operating model. It reuses the existing rules, it adds none:
 * <ul>
 *   <li>the organization's model comes from Rider_UAM's internal operating-model lookup ({@link OperatingModelClient}, the one the
 *       franchise proposals' {@code FranchiseModelGuard} uses);</li>
 *   <li>the place's franchise is the customer's own franchise (chosen by code at sign-up or set by the franchise person who added
 *       them), as franchise proposals already do, so a matrimony sale needs no place lookup;</li>
 *   <li>DIRECT, or any value this version does not know, is the organization: no franchise, no owner or agent share;</li>
 *   <li>FRANCHISE or HYBRID with a customer in a franchise is that franchise; HYBRID with a customer in no franchise (a place no
 *       franchise covers) is the organization. A FRANCHISE organization's customer in no franchise is booked to the organization
 *       too (the sale is already paid, so it cannot be refused) and logged.</li>
 * </ul>
 * A UAM outage surfaces as {@code DownstreamUnavailableException}: the caller keeps the sale unresolved and tries again, it never
 * books a sale under a guessed operator.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class MatrimonySaleOperatorResolver {

    private final OperatingModelClient models;

    /** The sale's operator and its franchise (null for the organization). */
    public record Operator(OperatorType type, String franchiseId) {
        static Operator organization() {
            return new Operator(OperatorType.ORGANIZATION, null);
        }
    }

    /**
     * @param tenantId            the sale's organization
     * @param customerFranchiseId the customer's franchise, or null
     * @throws com.railcab.resilient.DownstreamUnavailableException when UAM cannot answer
     */
    public Operator resolve(String tenantId, String customerFranchiseId) {
        String model = models.modelOf(tenantId).orElse(null);
        boolean franchised = UamIdentityConstants.MODEL_FRANCHISE.equalsIgnoreCase(model)
                || UamIdentityConstants.MODEL_HYBRID.equalsIgnoreCase(model);
        if (!franchised) {
            return Operator.organization();
        }
        if (customerFranchiseId == null || customerFranchiseId.isBlank()) {
            if (UamIdentityConstants.MODEL_FRANCHISE.equalsIgnoreCase(model)) {
                log.warn("matrimony.sale.operator.no-franchise tenantId={}: a FRANCHISE organization's customer is in no franchise; "
                        + "the sale is booked to the organization", tenantId);
            }
            return Operator.organization();
        }
        return new Operator(OperatorType.FRANCHISE, customerFranchiseId.trim());
    }
}
