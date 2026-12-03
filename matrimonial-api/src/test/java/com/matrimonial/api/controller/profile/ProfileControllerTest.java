package com.matrimonial.api.controller.profile;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.matrimonial.api.config.RestAccessDeniedHandler;
import com.matrimonial.api.config.RestAuthenticationEntryPoint;
import com.matrimonial.api.config.I18nConfig;
import com.matrimonial.api.service.config.SecurityPolicyService;
import com.matrimonial.api.config.CorsProperties;
import com.matrimonial.api.service.ratelimit.RateLimiterService;
import com.matrimonial.api.service.config.OperationalSettingsService;
import com.matrimonial.api.config.SecurityConfig;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.dto.BlockedProfileResponse;
import com.matrimonial.api.dto.CreateProfileRequest;
import com.matrimonial.api.dto.OtherProfileResponse;
import com.matrimonial.api.dto.PreferenceRequest;
import com.matrimonial.api.dto.PreferenceResponse;
import com.matrimonial.api.dto.ProfileResponse;
import com.matrimonial.api.exception.ProfileAlreadyExistsException;
import com.matrimonial.api.exception.ProfileNotFoundException;
import com.matrimonial.api.service.identity.UamTokenVerifier;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.repository.UserSessionRepository;
import com.matrimonial.api.service.moderation.BlockService;
import com.matrimonial.api.service.account.AccountActivationGuard;
import com.matrimonial.api.service.payment.ContactRevealService;
import com.matrimonial.api.service.profile.FavoriteService;
import com.matrimonial.api.service.profile.PreferenceService;
import com.matrimonial.api.service.profile.ProfileService;
import com.matrimonial.api.service.profile.ProfileViewService;
import com.matrimonial.api.service.referral.ReferralService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProfileController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, I18nConfig.class, RateLimiterService.class, CorsProperties.class})
class ProfileControllerTest {
    @MockBean
    private com.matrimonial.api.service.ratelimit.BrowseRateLimiter browseRateLimiter;

    @MockBean
    private OperationalSettingsService operationalSettingsService;
    @MockBean
    private SecurityPolicyService securityPolicyService;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private ProfileService profileService;



    @MockBean
    private PreferenceService preferenceService;

    @MockBean
    private UamTokenVerifier tokenVerifier;

    @MockBean
    private UserRepository userRepository;

    @MockBean
    private UserSessionRepository userSessionRepository;

    @MockBean
    private BlockService blockService;

    @MockBean
    private ReferralService referralService;

    @MockBean
    private FavoriteService favoriteService;

    @MockBean
    private ProfileViewService profileViewService;

    @MockBean
    private ContactRevealService contactRevealService;

    @MockBean
    private AccountActivationGuard accountActivationGuard;

    @Test
    @WithMockUser(username = "user-1")
    void createProfileReturnsCreatedOnSuccess() throws Exception {
        CreateProfileRequest request = new CreateProfileRequest();
        request.setFullName("Alice Smith");
        request.setGender(DomainEnums.Gender.FEMALE);
        request.setDateOfBirth(LocalDate.now().minusYears(25));
        request.setMaritalStatus(DomainEnums.MaritalStatus.NEVER_MARRIED);

        when(profileService.createProfile(eq("user-1"), any(CreateProfileRequest.class)))
                .thenReturn(ProfileResponse.builder().id("profile-1").fullName("Alice Smith").build());

        mockMvc.perform(post("/api/v1/matrimony/profiles")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("profile-1"))
                .andExpect(jsonPath("$.fullName").value("Alice Smith"));
    }

    @Test
    @WithMockUser(username = "user-1")
    void createProfileReturnsConflictWhenAlreadyExists() throws Exception {
        CreateProfileRequest request = new CreateProfileRequest();
        request.setFullName("Alice Smith");
        request.setGender(DomainEnums.Gender.FEMALE);
        request.setDateOfBirth(LocalDate.now().minusYears(25));
        request.setMaritalStatus(DomainEnums.MaritalStatus.NEVER_MARRIED);

        when(profileService.createProfile(eq("user-1"), any(CreateProfileRequest.class)))
                .thenThrow(new ProfileAlreadyExistsException());

        mockMvc.perform(post("/api/v1/matrimony/profiles")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("PROFILE_ALREADY_EXISTS"));
    }

    @Test
    @WithMockUser(username = "user-1")
    void createProfileReturnsBadRequestForMissingFullName() throws Exception {
        CreateProfileRequest request = new CreateProfileRequest();
        request.setGender(DomainEnums.Gender.FEMALE);
        request.setDateOfBirth(LocalDate.now().minusYears(25));
        request.setMaritalStatus(DomainEnums.MaritalStatus.NEVER_MARRIED);

        mockMvc.perform(post("/api/v1/matrimony/profiles")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
    }

    @Test
    @WithMockUser(username = "user-2")
    void getOwnProfileReturnsNotFoundWhenMissing() throws Exception {
        when(profileService.getOwnProfile("user-2")).thenThrow(new ProfileNotFoundException());

        mockMvc.perform(get("/api/v1/matrimony/profiles/me"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("PROFILE_NOT_FOUND"));
    }

    @Test
    @WithMockUser(username = "user-3")
    void getOwnProfileReturnsOkWhenPresent() throws Exception {
        when(profileService.getOwnProfile("user-3"))
                .thenReturn(ProfileResponse.builder().id("profile-3").fullName("Carol").build());

        mockMvc.perform(get("/api/v1/matrimony/profiles/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Carol"));
    }

    @Test
    @WithMockUser(username = "user-3")
    void getOwnPreferenceReturnsOk() throws Exception {
        when(preferenceService.getOwnPreference("user-3"))
                .thenReturn(PreferenceResponse.builder().minAge(18).maxAge(99).build());

        mockMvc.perform(get("/api/v1/matrimony/profiles/me/preference"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.minAge").value(18));
    }

    @Test
    @WithMockUser(username = "user-3")
    void updateOwnPreferenceReturnsOk() throws Exception {
        PreferenceRequest request = new PreferenceRequest();
        request.setMinAge(25);
        request.setMaxAge(35);

        when(preferenceService.updatePreference(eq("user-3"), any(PreferenceRequest.class)))
                .thenReturn(PreferenceResponse.builder().minAge(25).maxAge(35).build());

        mockMvc.perform(put("/api/v1/matrimony/profiles/me/preference")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.minAge").value(25))
                .andExpect(jsonPath("$.maxAge").value(35));
    }

    @Test
    @WithMockUser(username = "user-1")
    void getOtherProfileReturnsRedactedOrFullDetailFromService() throws Exception {
        when(profileService.getOtherProfile("user-1", "profile-9")).thenReturn(
                OtherProfileResponse.builder().id("profile-9").fullName("Dave").age(30).fullProfileVisible(false).build());

        mockMvc.perform(get("/api/v1/matrimony/profiles/profile-9"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Dave"))
                .andExpect(jsonPath("$.fullProfileVisible").value(false));
    }

    @Test
    @WithMockUser(username = "user-1")
    void getOtherProfileReturnsTheManagingAgentAndNeverTheOwnersContactInfo() throws Exception {
        when(profileService.getOtherProfile("user-1", "profile-9")).thenReturn(
                OtherProfileResponse.builder().id("profile-9").fullName("Dave").age(30)
                        .managingAgent(new OtherProfileResponse.ManagingAgent("agent-1", "Asha", "9000000001", "asha@example.com"))
                        .build());

        mockMvc.perform(get("/api/v1/matrimony/profiles/profile-9"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.managingAgent.name").value("Asha"))
                .andExpect(jsonPath("$.managingAgent.phoneNumber").value("9000000001"))
                .andExpect(jsonPath("$.phoneNumber").doesNotExist())
                .andExpect(jsonPath("$.email").doesNotExist());
    }

    @Test
    @WithMockUser(username = "user-1")
    void getOtherProfileReturnsNotFoundWhenMissing() throws Exception {
        when(profileService.getOtherProfile("user-1", "missing")).thenThrow(new ProfileNotFoundException());

        mockMvc.perform(get("/api/v1/matrimony/profiles/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("PROFILE_NOT_FOUND"));
    }

    @Test
    @WithMockUser(username = "user-1")
    void getOtherProfileTranslatesErrorMessagePerAcceptLanguageHeader() throws Exception {
        when(profileService.getOtherProfile("user-1", "missing")).thenThrow(new ProfileNotFoundException());

        mockMvc.perform(get("/api/v1/matrimony/profiles/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Profile not found"));

        mockMvc.perform(get("/api/v1/matrimony/profiles/missing").header("Accept-Language", "hi"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("प्रोफाइल नहीं मिली"));

        mockMvc.perform(get("/api/v1/matrimony/profiles/missing").header("Accept-Language", "te"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("ప్రొఫైల్ కనుగొనబడలేదు"));
    }

    @Test
    @WithMockUser(username = "user-1")
    void blockProfileReturnsCreated() throws Exception {
        mockMvc.perform(post("/api/v1/matrimony/profiles/profile-9/block"))
                .andExpect(status().isCreated());

        verify(blockService).blockProfile("user-1", "profile-9");
    }

    @Test
    @WithMockUser(username = "user-1")
    void unblockProfileReturnsNoContent() throws Exception {
        mockMvc.perform(delete("/api/v1/matrimony/profiles/profile-9/block"))
                .andExpect(status().isNoContent());

        verify(blockService).unblockProfile("user-1", "profile-9");
    }

    @Test
    @WithMockUser(username = "user-1")
    void listBlockedReturnsOk() throws Exception {
        when(blockService.listBlockedPage(eq("user-1"), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(
                BlockedProfileResponse.builder().profileId("profile-9").fullName("Dave").blockedAt(Instant.now()).build())));

        mockMvc.perform(get("/api/v1/matrimony/profiles/blocked"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].profileId").value("profile-9"));
    }

    @Test
    @WithMockUser(username = "user-1")
    void listMyReferralsReturnsOk() throws Exception {
        when(referralService.listMyReferralsPage(eq("user-1"), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(
                com.matrimonial.api.dto.ReferredUserResponse.builder()
                        .referredUserId("user-2").referredProfileId("profile-2").referredProfileFullName("Bob")
                        .createdAt(Instant.now()).build())));

        mockMvc.perform(get("/api/v1/matrimony/profiles/me/referrals"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].referredUserId").value("user-2"))
                .andExpect(jsonPath("$.content[0].referredProfileFullName").value("Bob"));
    }
}
