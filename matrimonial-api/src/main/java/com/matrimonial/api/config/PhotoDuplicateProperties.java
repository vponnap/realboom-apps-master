package com.matrimonial.api.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Settings of the same-picture warning when a photo is added to a profile. */
@Data
@ConfigurationProperties(prefix = "app.photo-duplicates")
public class PhotoDuplicateProperties {

    /** Whether photos are hashed and compared. */
    private boolean enabled = true;

    /**
     * Most bits two photo hashes may differ by to count as the same picture. Capped at 3: the lookup splits the hash into four bands,
     * which only guarantees finding matches up to that distance.
     */
    private int maxDistance = 3;
}
