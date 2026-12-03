package com.matrimonial.api.repository.document;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "photo_hashes")
public class PhotoHashDocument {
    @Id
    private String id;
    private String tenantId;
    private String profileId;
    private String photoId;
    private long hash;
    private int band0;
    private int band1;
    private int band2;
    private int band3;
    private Instant createdAt;
}
