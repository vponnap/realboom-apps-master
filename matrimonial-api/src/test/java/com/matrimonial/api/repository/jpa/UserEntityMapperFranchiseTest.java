package com.matrimonial.api.repository.jpa;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.User;

/** The franchise of a customer survives a write and a read on the JPA path; a row from before franchises reads as none. */
class UserEntityMapperFranchiseTest {
    private final UserEntityMapper mapper = new UserEntityMapper();

    @Test
    void theFranchiseSurvivesAWriteAndARead() {
        User user = User.builder().id("u").email("u@x.com").roles(List.of(DomainEnums.Role.CUSTOMER))
                .accountStatus(DomainEnums.AccountStatus.ACTIVE).franchiseId("fr-1").build();

        UserEntity entity = mapper.toEntity(user);

        assertThat(entity.getFranchiseId()).isEqualTo("fr-1");
        assertThat(mapper.toDomain(entity).getFranchiseId()).isEqualTo("fr-1");
    }

    @Test
    void aRowWithoutAFranchiseReadsAsNone() {
        User user = User.builder().id("u").email("u@x.com").roles(List.of(DomainEnums.Role.CUSTOMER))
                .accountStatus(DomainEnums.AccountStatus.ACTIVE).build();

        assertThat(mapper.toDomain(mapper.toEntity(user)).getFranchiseId()).isNull();
    }
}
