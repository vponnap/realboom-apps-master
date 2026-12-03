package com.matrimonial.api.repository.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.repository.document.UserDocument;

/** The franchise of a customer survives a write and a read on the Mongo path; a record from before franchises reads as none. */
class UserMapperFranchiseTest {
    private final UserMapper mapper = new UserMapper();

    @Test
    void theFranchiseSurvivesAWriteAndARead() {
        User user = User.builder().id("u").email("u@x.com").roles(List.of(DomainEnums.Role.CUSTOMER))
                .accountStatus(DomainEnums.AccountStatus.ACTIVE).franchiseId("fr-1").build();

        UserDocument document = mapper.toDocument(user);

        assertThat(document.getFranchiseId()).isEqualTo("fr-1");
        assertThat(mapper.toDomain(document).getFranchiseId()).isEqualTo("fr-1");
    }

    @Test
    void aDocumentWrittenBeforeFranchisesReadsAsNone() {
        UserDocument legacy = UserDocument.builder().id("u").email("u@x.com").roles(List.of(DomainEnums.Role.CUSTOMER))
                .accountStatus(DomainEnums.AccountStatus.ACTIVE).build();

        assertThat(mapper.toDomain(legacy).getFranchiseId()).isNull();
    }
}
