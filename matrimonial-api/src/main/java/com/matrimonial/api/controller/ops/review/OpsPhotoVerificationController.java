package com.matrimonial.api.controller.ops.review;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.PhotoVerificationQueueItemResponse;
import com.matrimonial.api.dto.ReviewDecisionRequest;
import com.matrimonial.api.exception.PhotoNotFoundException;
import com.matrimonial.api.service.ops.PhotoVerificationService;
import com.matrimonial.api.service.storage.FileStorageService;
import com.matrimonial.api.service.storage.StoredFile;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/ops/photos")
@RequiredArgsConstructor
public class OpsPhotoVerificationController {

    private final PhotoVerificationService photoVerificationService;
    private final FileStorageService fileStorageService;

    @GetMapping("/verification-queue")
    public ResponseEntity<Page<PhotoVerificationQueueItemResponse>> queue(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.ASC) Pageable pageable) {
        return ResponseEntity.ok(photoVerificationService.queue(pageable));
    }

    /**
     * Ops has no Profile of their own, so the customer-facing photo endpoint (which
     * gates by the viewer's own profile/match status) isn't usable here - this serves
     * the original, unblurred bytes directly for moderation, bypassing that gate.
     */
    @GetMapping("/{photoId}")
    public ResponseEntity<byte[]> getPhoto(@PathVariable String photoId) {
        StoredFile stored = fileStorageService.retrieve(photoId).orElseThrow(PhotoNotFoundException::new);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(stored.getContentType()))
                .body(stored.getContent());
    }

    @PostMapping("/{photoId}/verify")
    public ResponseEntity<Void> verify(Authentication authentication, @PathVariable String photoId) {
        photoVerificationService.verify(authentication.getName(), photoId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{photoId}/reject")
    public ResponseEntity<Void> reject(@PathVariable String photoId, @RequestBody ReviewDecisionRequest request) {
        photoVerificationService.reject(photoId, request.getNotes());
        return ResponseEntity.noContent().build();
    }
}
