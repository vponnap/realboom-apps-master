package com.rider.customerservice.support.repository.jpa;

import com.rider.customerservice.support.entity.SupportTicketEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Spring Data JPA binding for {@code customer_support_tickets}. Not injected directly — see {@link SupportTicketRepositoryImpl}. */
interface JpaSupportTicketRepository extends JpaRepository<SupportTicketEntity, String> {

    List<SupportTicketEntity> findTop50ByUserIdOrderByCreatedAtDesc(String userId);

    void deleteByUserId(String userId);
}
