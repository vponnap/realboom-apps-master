package com.rider.customerservice.customer.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** Ported verbatim (package-adapted) from Rider_BookingsAPI's customer/persistence/jpa/SearchHistoryEntity.java. */
@Entity
@Table(name = "search_history")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SearchHistoryEntity {
    @Id
    private String id;
    private String userId;
    private String searchItem;
    private LocalDateTime createdAt;
}
