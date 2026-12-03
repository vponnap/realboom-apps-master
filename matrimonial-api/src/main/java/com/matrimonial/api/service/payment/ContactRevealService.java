package com.matrimonial.api.service.payment;

import com.matrimonial.api.domain.ContactReveal;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.exception.InsufficientCreditsException;
import com.matrimonial.api.exception.ProfileNotFoundException;
import com.matrimonial.api.repository.ContactRevealRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.service.wallet.CreditAction;
import com.matrimonial.api.service.wallet.WalletCreditService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * The payment gate ProfileController applies on top of ProfileVisibilityService.isContactInfoVisible
 * (see that method's Javadoc and OtherProfileResponse.phoneNumber/email) - lives in the payment
 * package, not profile, since ProfileService must not depend on SubscriptionService.
 *
 * The first reveal of a given target is paid from the viewer's RealBoom wallet (CONSUME, idempotency key
 * {@code MATRIMONY:CONTACT_REVEAL:<viewerUserId>:<viewedProfileId>}); repeat views are never charged again.
 *
 * @deprecated No longer called: a customer's phone and email are never returned to another customer; introductions go through
 *     the managing agent ({@code OtherProfileResponse.managingAgent}). Kept only until the CONTACT_REVEAL credit price, the plan
 *     field {@code contactViews} and the {@code contact_reveals} rows are retired.
 */
@Deprecated
@Service
@RequiredArgsConstructor
public class ContactRevealService {

    private final ContactRevealRepository contactRevealRepository;
    private final SubscriptionService subscriptionService;
    private final WalletCreditService walletCreditService;
    private final ProfileRepository profileRepository;

    /**
     * Charges the configured contact-reveal price on first access to a given target - never on repeat views or for
     * an active subscriber. Returns false when the wallet balance can not cover it; a wallet outage surfaces as 503.
     */
    public boolean hasAccess(String viewerProfileId, String viewedProfileId) {
        if (viewerProfileId.equals(viewedProfileId)) {
            return true;
        }
        if (contactRevealRepository.findByViewerProfileIdAndViewedProfileId(viewerProfileId, viewedProfileId).isPresent()) {
            return true;
        }
        var membership = subscriptionService.activeMembership(viewerProfileId);
        if (membership.isPresent()) {
            int included = membership.get().plan().getContactViews();
            if (included < 0) {
                return true;
            }
            // A capped plan includes that many reveals while it runs; past the cap each new one is paid from the wallet.
            if (included > 0 && contactRevealRepository.countByViewerProfileIdAndRevealedAtAfter(viewerProfileId,
                    membership.get().subscription().getStartedAt().minusMillis(1)) < included) {
                contactRevealRepository.save(ContactReveal.builder()
                        .viewerProfileId(viewerProfileId)
                        .viewedProfileId(viewedProfileId)
                        .revealedAt(Instant.now())
                        .build());
                return true;
            }
        }
        String viewerUserId = profileRepository.findById(viewerProfileId).map(Profile::getUserId)
                .orElseThrow(ProfileNotFoundException::new);
        try {
            walletCreditService.spend(viewerUserId, CreditAction.CONTACT_REVEAL, viewedProfileId, viewedProfileId,
                    () -> contactRevealRepository.save(ContactReveal.builder()
                            .viewerProfileId(viewerProfileId)
                            .viewedProfileId(viewedProfileId)
                            .revealedAt(Instant.now())
                            .build()));
        } catch (InsufficientCreditsException e) {
            return false;
        }
        return true;
    }
}
