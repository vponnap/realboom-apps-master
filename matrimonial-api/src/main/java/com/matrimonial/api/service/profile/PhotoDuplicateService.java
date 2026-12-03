package com.matrimonial.api.service.profile;

import com.matrimonial.api.config.PhotoDuplicateProperties;
import com.matrimonial.api.domain.PhotoHash;
import com.matrimonial.api.repository.PhotoHashRepository;
import com.matrimonial.api.util.PhotoHasher;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.HashSet;
import java.util.OptionalLong;
import java.util.Set;

/**
 * Notices the same picture on two profiles of one organization (for example one customer registered twice by two agents). Every photo
 * added gets a perceptual hash; the new photo's hash is compared with the organization's others and the number of OTHER profiles that
 * already have an almost identical picture is returned. Only that number is ever shown, and only to staff: which profiles they are is
 * not revealed. Best effort: a picture that cannot be read, or a failure here, never stops the upload and counts as no match.
 */
@Service
@RequiredArgsConstructor
public class PhotoDuplicateService {

    private static final Logger log = LoggerFactory.getLogger(PhotoDuplicateService.class);
    /** The largest distance the four-band lookup can guarantee to find. */
    private static final int MAX_GUARANTEED_DISTANCE = 3;
    private static final String LEGACY_TENANT = "default";

    private final PhotoHashRepository hashes;
    private final PhotoDuplicateProperties properties;
    private final Clock clock;

    /** Records the photo's hash and returns how many other profiles already have a nearly identical picture. */
    public int checkAndRecord(String tenantId, String profileId, String photoId, byte[] imageBytes) {
        if (!properties.isEnabled()) {
            return 0;
        }
        try {
            OptionalLong computed = PhotoHasher.dHash(imageBytes);
            if (computed.isEmpty()) {
                return 0;
            }
            long hash = computed.getAsLong();
            String tenant = tenantId == null || tenantId.isBlank() ? LEGACY_TENANT : tenantId;
            int limit = Math.min(Math.max(properties.getMaxDistance(), 0), MAX_GUARANTEED_DISTANCE);
            Set<String> others = new HashSet<>();
            for (PhotoHash candidate : hashes.findCandidates(tenant, PhotoHasher.band(hash, 0), PhotoHasher.band(hash, 1),
                    PhotoHasher.band(hash, 2), PhotoHasher.band(hash, 3))) {
                if (!profileId.equals(candidate.getProfileId()) && PhotoHasher.distance(hash, candidate.getHash()) <= limit) {
                    others.add(candidate.getProfileId());
                }
            }
            hashes.save(PhotoHash.builder()
                    .tenantId(tenant).profileId(profileId).photoId(photoId).hash(hash)
                    .band0(PhotoHasher.band(hash, 0)).band1(PhotoHasher.band(hash, 1))
                    .band2(PhotoHasher.band(hash, 2)).band3(PhotoHasher.band(hash, 3))
                    .createdAt(clock.instant()).build());
            return others.size();
        } catch (RuntimeException e) {
            log.warn("photo.duplicate.check.failed photoId={} reason={}", photoId, e.getClass().getSimpleName());
            return 0;
        }
    }
}
