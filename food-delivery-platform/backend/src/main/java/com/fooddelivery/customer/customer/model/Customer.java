package com.fooddelivery.customer.customer.model;

import java.time.*;
import java.util.Set;
import lombok.*;
import org.springframework.data.annotation.*;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("customers")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Customer {
  @Id private String customerId;
  private String firstName;
  private String lastName;

  @Indexed(unique = true, sparse = true)
  private String email;

  @Indexed(unique = true, sparse = true)
  private String mobile;

  private String password;
  private String profileImage;
  private LocalDate dateOfBirth;
  private String gender;
  @Builder.Default private boolean emailVerified = false;
  @Builder.Default private boolean mobileVerified = false;
  @Builder.Default private AccountStatus accountStatus = AccountStatus.ACTIVE;
  @Builder.Default private Set<Role> roles = Set.of(Role.CUSTOMER);
  @CreatedDate private Instant createdAt;
  @LastModifiedDate private Instant updatedAt;
}
