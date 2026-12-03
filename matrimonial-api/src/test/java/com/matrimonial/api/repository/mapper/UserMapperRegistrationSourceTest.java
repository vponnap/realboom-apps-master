package com.matrimonial.api.repository.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.repository.document.UserDocument;

class UserMapperRegistrationSourceTest {
    private final UserMapper mapper = new UserMapper();

    @Test
    void theSourceSurvivesAWriteAndARead() {
        User user = User.builder().id("u").email("u@x.com").roles(List.of(DomainEnums.Role.CUSTOMER))
                .accountStatus(DomainEnums.AccountStatus.PENDING_ACTIVATION)
                .registrationSource(DomainEnums.RegistrationSource.AGENT).build();

        assertThat(mapper.toDomain(mapper.toDocument(user)).getRegistrationSource()).isEqualTo(DomainEnums.RegistrationSource.AGENT);
    }

    @Test
    void aDocumentWrittenBeforeTheSourceWasTrackedReadsAsSelf() {
        UserDocument legacy = UserDocument.builder().id("u").email("u@x.com").roles(List.of(DomainEnums.Role.CUSTOMER))
                .accountStatus(DomainEnums.AccountStatus.ACTIVE).build();

        assertThat(mapper.toDomain(legacy).getRegistrationSource()).isEqualTo(DomainEnums.RegistrationSource.SELF);
    }
}
