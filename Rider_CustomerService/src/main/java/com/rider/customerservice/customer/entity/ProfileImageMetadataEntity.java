package com.rider.customerservice.customer.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Ported verbatim (package-adapted) from Rider_BookingsAPI's
 * customer/persistence/jpa/ProfileImageMetadataEntity.java. Actual file storage
 * (local disk/S3 upload handling) is out of scope for this consolidation pass — see
 * README for what was intentionally left out.
 */
@Entity
@Table(name = "profile_image_metadata")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProfileImageMetadataEntity {
    @Id
    private String id;
    private String productName;
    private String fileName;
    private String filePath;
    private String fileStatus;
    private String fileUploadedDate;
    private String fileUploadedTime;
}
