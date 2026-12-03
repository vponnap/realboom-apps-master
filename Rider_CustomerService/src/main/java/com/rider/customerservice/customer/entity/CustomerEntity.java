package com.rider.customerservice.customer.entity;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * JPA mapping of the Customer domain, ported from Rider_BookingsAPI's
 * customer/persistence/jpa/CustomerEntity.java (package-adapted), field-for-field EXCEPT:
 *   - walletBalance is deliberately NOT mapped here. The `customers.wallet_balance` column
 *     still exists in the migration for schema fidelity with the monolith, but it is
 *     vestigial/unused — Rider_PaymentService owns wallet balance as a value derived from
 *     its own wallet_transactions ledger, and mapping it here would create a second,
 *     divergent source of truth.
 *   - preferredPaymentMethod IS kept: it's a preference, not a balance.
 *
 * savedPlaces (List<Map<String,String>> in the domain/DTO layer) is stored as a JSON text
 * column (savedPlacesJson), same pattern as the monolith.
 */
@Entity
@Table(name = "customers")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CustomerEntity {
    @Id
    private String id;
    private String name;

    /** The organization this record belongs to (the creating caller's session organization); null for records stored before organizations. */
    private String tenantId;
    /** Unique per organization (partial indexes in V7), enforced in code by the organization-scoped existence check. */
    private String phoneNumber;
    private String email;
    @Column(unique = true)
    private String firebaseUid;
    private String authProvider;
    private String profilePhotoUrl;
    private String profileImageMetadataId;
    private String profileImageFileName;
    private String profileImageStatus;
    private String city;
    private String onboardingStatus;

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "name", column = @Column(name = "emergency_contact_name")),
            @AttributeOverride(name = "phone", column = @Column(name = "emergency_contact_phone")),
            @AttributeOverride(name = "notifyOnRideStart", column = @Column(name = "emergency_contact_notify_on_ride_start")),
            @AttributeOverride(name = "notifyOnRideEnd", column = @Column(name = "emergency_contact_notify_on_ride_end"))
    })
    private EmergencyContactEmbeddable emergencyContact;

    @Enumerated(EnumType.STRING)
    @Builder.Default
    private AccountStatus status = AccountStatus.ACTIVE;
    private LocalDateTime suspendedUntil;
    /** Admin-supplied reason for the current suspension (V4 migration); cleared on reactivation. */
    @Column(length = 1000)
    private String suspensionReason;
    /** Admin user id that applied the current suspension (V4 migration); cleared on reactivation. */
    private String suspendedBy;

    // NOTE: wallet_balance intentionally not mapped — see class javadoc.
    private String preferredPaymentMethod;
    private Boolean notificationsEnabled;
    private Boolean loginAlerts;
    private Boolean personalizedOffers;
    private Boolean usageAnalytics;
    private Boolean locationHistory;

    @Column(columnDefinition = "text")
    private String savedPlacesJson;

    /** Eager: the profile response is built after the repository call returns (open-in-view is off), so a lazy
     *  collection would fail with "no Session" when the JSON is written. It is a handful of short strings. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "customer_ride_preferences", joinColumns = @JoinColumn(name = "customer_id"))
    @Column(name = "preference")
    private List<String> ridePreferences;

    private String alternatePhone;
    private String gender;
    private String dateOfBirth;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    /** When the welcome credits reached the wallet (V8 migration); null until then. */
    private LocalDateTime welcomeCreditsGrantedAt;

    @ElementCollection
    @CollectionTable(name = "customer_fcm_tokens", joinColumns = @JoinColumn(name = "customer_id"))
    @Column(name = "token")
    private List<String> fcmTokens;

    @Version
    private Long version;
}
