package com.matrimonial.api.service.account;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.dto.AccountSelfResponse;
import com.matrimonial.api.exception.CustomerNotFoundException;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.storage.FileStorageService;
import com.matrimonial.api.util.ProfileVerificationCalculator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

/**
 * What a member can do with their own matrimony account. Sign-in, passwords and sessions belong to Rider_UAM; this is the
 * part that is this application's own: its view of the account (status, verification level), the language its messages use,
 * pausing or leaving the app (hiding or anonymising the profile) and signing out of it everywhere.
 */
@Service
@RequiredArgsConstructor
public class AccountService {

    private final UserRepository userRepository;
    private final ProfileRepository profileRepository;
    private final FileStorageService fileStorageService;

    public AccountSelfResponse getSelf(String userId) {
        User user = findUserOrThrow(userId);
        boolean photoVerified = profileRepository.findByUserId(userId)
                .map(profile -> fileStorageService.hasAnyVerifiedPhoto(profile.getPhotoIds()))
                .orElse(false);
        return AccountSelfResponse.builder()
                .userId(user.getId())
                .email(user.getEmail())
                .roles(user.getRoles())
                .accountStatus(user.getAccountStatus())
                .emailVerified(user.isVerified())
                .phoneNumber(user.getPhoneNumber())
                .phoneVerified(user.isPhoneVerified())
                .avatarFileId(user.getAvatarFileId())
                .photoVerified(photoVerified)
                .verificationLevel(ProfileVerificationCalculator.level(user.isVerified(), photoVerified))
                .createdAt(user.getCreatedAt())
                .build();
    }

    public void updateLanguage(String userId, DomainEnums.Language preferredLanguage) {
        User user = findUserOrThrow(userId);
        user.setPreferredLanguage(preferredLanguage);
        user.setUpdatedAt(Instant.now());
        userRepository.save(user);
    }

    /**
     * Reversible and not a security event, so no token is revoked. The next sign-in turns the account back to ACTIVE (see
     * {@code UamUserMirror}).
     */
    public void deactivate(String userId) {
        User user = findUserOrThrow(userId);
        user.setAccountStatus(DomainEnums.AccountStatus.DEACTIVATED);
        user.setUpdatedAt(Instant.now());
        userRepository.save(user);
    }

    /** Every token issued to this member before now stops working here, including the one used for this call. */
    public void logoutAllDevices(String userId) {
        User user = findUserOrThrow(userId);
        Instant now = Instant.now();
        user.setTokensValidAfter(now);
        user.setUpdatedAt(now);
        userRepository.save(user);
    }

    /**
     * Permanent, unlike {@link #deactivate}. Marks the account deleted (so no token is accepted for it again), and anonymises
     * the profile: its reviewStatus becomes REJECTED, which the existing visibility rules already use to hide it from
     * search, matching, interests and photos. Interests, messages and reports are kept so the other party's history still
     * resolves to the anonymised profile.
     */
    public void deleteAccount(String userId) {
        User user = findUserOrThrow(userId);
        Instant now = Instant.now();
        user.setAccountStatus(DomainEnums.AccountStatus.DELETED);
        user.setTokensValidAfter(now);
        user.setUpdatedAt(now);
        userRepository.save(user);
        profileRepository.findByUserId(userId).ifPresent(profile -> anonymize(profile, now));
    }

    private void anonymize(Profile profile, Instant now) {
        for (String photoId : profile.getPhotoIds()) {
            fileStorageService.delete(photoId);
        }
        profile.setFullName("Deleted User");
        profile.setCommunity(null);
        profile.setReligion(null);
        profile.setMotherTongue(null);
        profile.setEducation(null);
        profile.setProfession(null);
        profile.setAnnualIncome(null);
        profile.setAnnualIncomeCurrency(null);
        profile.setCountry(null);
        profile.setState(null);
        profile.setCity(null);
        profile.setAboutMe(null);
        profile.setDiet(null);
        profile.setGothram(null);
        profile.setNakshatra(null);
        profile.setBodyType(null);
        profile.setFamilyType(null);
        profile.setFamilyValues(null);
        profile.setCreatedBy(null);
        profile.setPhotoIds(List.of());
        profile.setReviewStatus(DomainEnums.ReviewStatus.REJECTED);
        profile.setUpdatedAt(now);
        profileRepository.save(profile);
    }

    private User findUserOrThrow(String userId) {
        return userRepository.findById(userId).orElseThrow(CustomerNotFoundException::new);
    }
}
