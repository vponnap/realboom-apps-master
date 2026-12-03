package com.fooddelivery.customer.admin.model;

import java.time.Instant;
import lombok.*;
import org.springframework.data.annotation.*;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("admin_users")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminUser {
  @Id private String adminId;
  private String firstName;
  private String lastName;

  @Indexed(unique = true)
  private String email;

  @Indexed(unique = true)
  private String mobile;

  private String password;
  private String profileImage;
  @Builder.Default private String status = "ACTIVE";
  @CreatedDate private Instant createdAt;
  @LastModifiedDate private Instant updatedAt;
}
