package com.matrimonial.api.controller.profile;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.PhotoUploadResponse;
import com.matrimonial.api.service.profile.ProfilePhotoService;
import com.matrimonial.api.service.storage.StoredFile;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping(ApiPaths.BASE + "/profiles")
@RequiredArgsConstructor
public class PhotoController {

    private final ProfilePhotoService profilePhotoService;
    private final com.matrimonial.api.service.ratelimit.BrowseRateLimiter browseLimiter;
    private final com.matrimonial.api.service.profile.PhotoDuplicateService photoDuplicates;
    private final com.matrimonial.api.service.profile.ProfileService profileService;

    @PostMapping(value = "/me/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<PhotoUploadResponse> uploadPhoto(Authentication authentication,
                                                             @RequestParam("file") MultipartFile file) {
        String photoId = profilePhotoService.uploadPhoto(authentication.getName(), file);
        // Hashed so it can be compared with other uploads; the member is never told whether another profile has the same picture.
        try {
            photoDuplicates.checkAndRecord(com.matrimonial.api.service.identity.CallerTenant.of(authentication),
                    profileService.findOwnProfileOrThrow(authentication.getName()).getId(), photoId, file.getBytes());
        } catch (java.io.IOException | RuntimeException e) {
            // The comparison is best effort and never fails the upload.
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(PhotoUploadResponse.builder().photoId(photoId).build());
    }

    @GetMapping("/{profileId}/photos/{photoId}")
    public ResponseEntity<byte[]> getPhoto(Authentication authentication, @PathVariable String profileId, @PathVariable String photoId) {
        browseLimiter.checkPhoto(authentication.getName());
        StoredFile storedFile = profilePhotoService.getPhoto(authentication.getName(), profileId, photoId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(storedFile.getContentType()))
                .body(storedFile.getContent());
    }

    /** Promotes one of the caller's own photos to be the one shown everywhere else. */
    @PutMapping("/me/photos/{photoId}/primary")
    public ResponseEntity<Void> makePrimaryPhoto(Authentication authentication, @PathVariable String photoId) {
        profilePhotoService.makePrimaryPhoto(authentication.getName(), photoId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/me/photos/{photoId}")
    public ResponseEntity<Void> deletePhoto(Authentication authentication, @PathVariable String photoId) {
        profilePhotoService.deletePhoto(authentication.getName(), photoId);
        return ResponseEntity.noContent().build();
    }
}
