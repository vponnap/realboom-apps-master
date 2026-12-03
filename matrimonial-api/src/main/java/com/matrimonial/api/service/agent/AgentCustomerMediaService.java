package com.matrimonial.api.service.agent;

import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.dto.PreferenceRequest;
import com.matrimonial.api.dto.PreferenceResponse;
import com.matrimonial.api.exception.CustomerNotFoundException;
import com.matrimonial.api.exception.InvalidPhotoException;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.service.franchise.FranchiseBiodataService;
import com.matrimonial.api.service.franchise.FranchiseCustomerAccess;
import com.matrimonial.api.service.profile.PreferenceService;
import com.matrimonial.api.service.profile.ProfilePhotoService;
import com.matrimonial.api.service.storage.DmsClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/**
 * What an agent adds to a customer's profile on their behalf: photos, the horoscope and partner preferences. Each call first checks that
 * the customer is one the caller may reach (their organization, their franchise, and, for an agent who owns no franchise, one they
 * manage); anything else looks like a customer that does not exist. The files and preferences then go through the same services a
 * customer's own uploads use, so the same limits and checks apply.
 */
@Service
@RequiredArgsConstructor
public class AgentCustomerMediaService {

    private final FranchiseCustomerAccess access;
    private final ProfilePhotoService photos;
    private final PreferenceService preferences;
    private final ProfileRepository profiles;
    private final FranchiseBiodataService biodata;
    private final DmsClient dms;
    private final com.matrimonial.api.service.profile.PhotoDuplicateService photoDuplicates;

    /** What an agent's photo upload came to: the photo's id and how many other profiles already have a nearly identical picture. */
    public record PhotoUploaded(String photoId, int possibleDuplicates) {
    }

    /** Adds a photo to the customer's profile; also says whether the same picture is already on other profiles of the organization. */
    public PhotoUploaded uploadPhoto(String tenantId, String customerUserId, MultipartFile file) {
        access.requireUser(tenantId, customerUserId);
        String photoId = photos.uploadPhoto(customerUserId, file);
        int duplicates = 0;
        try {
            Profile profile = profiles.findByUserId(customerUserId).orElse(null);
            if (profile != null) {
                duplicates = photoDuplicates.checkAndRecord(tenantId, profile.getId(), photoId, file.getBytes());
            }
        } catch (IOException e) {
            // The photo is already stored; only the comparison is skipped.
            duplicates = 0;
        }
        return new PhotoUploaded(photoId, duplicates);
    }

    /** Saves the customer's partner preferences. */
    public PreferenceResponse savePreferences(String tenantId, String customerUserId, PreferenceRequest request) {
        access.requireUser(tenantId, customerUserId);
        return preferences.updatePreference(customerUserId, request);
    }

    /** Stores the horoscope in the document store and attaches it to the customer's biodata; returns the document id. */
    public String uploadHoroscope(String tenantId, String customerUserId, MultipartFile file) {
        access.requireUser(tenantId, customerUserId);
        Profile profile = profiles.findByUserId(customerUserId).orElseThrow(CustomerNotFoundException::new);
        if (file == null || file.isEmpty()) {
            throw new InvalidPhotoException("Choose a file to upload", "INVALID_PHOTO.emptyFile");
        }
        String contentType = file.getContentType();
        if (contentType == null || !AgentCustomerMediaConstants.HOROSCOPE_CONTENT_TYPES.contains(contentType.toLowerCase())) {
            throw new InvalidPhotoException("The horoscope must be a PDF, JPEG or PNG file", "INVALID_PHOTO.unsupportedType");
        }
        String documentId;
        try {
            documentId = dms.upload(customerUserId, file.getOriginalFilename() == null ? "horoscope" : file.getOriginalFilename(),
                    contentType, file.getBytes()).documentId();
        } catch (IOException e) {
            throw new InvalidPhotoException("Could not read the uploaded file", "INVALID_PHOTO.unreadableFile");
        }
        biodata.attachHoroscope(tenantId, profile.getId(), documentId);
        return documentId;
    }
}
