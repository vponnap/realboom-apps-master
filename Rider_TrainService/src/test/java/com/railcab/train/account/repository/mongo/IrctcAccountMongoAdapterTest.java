package com.railcab.train.account.repository.mongo;

import com.railcab.train.account.persistence.IrctcAccount;
import com.railcab.train.account.repository.IrctcAccountRepository;
import com.railcab.train.persistence.mongo.MongoPersistenceTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.mongodb.core.MongoTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@MongoPersistenceTest
class IrctcAccountMongoAdapterTest {

    @Autowired
    private IrctcAccountRepository accounts;
    @Autowired
    private MongoTemplate mongo;

    @BeforeEach
    void clean() {
        mongo.remove(new org.springframework.data.mongodb.core.query.Query(), "irctc_accounts");
    }

    private static IrctcAccount account(String userId, String login) {
        IrctcAccount a = new IrctcAccount();
        a.setUserId(userId);
        a.setIrctcUserLogin(login);
        return a;
    }

    @Test
    void irctcAccountConstraintsAndLookups() {
        IrctcAccount first = accounts.save(account("u1", "rail_user"));
        first.setIsPrimary(true);
        accounts.save(first);
        IrctcAccount second = accounts.save(account("u1", "other_login"));

        assertThat(accounts.findByUserIdExcludingStatus("u1", "deleted")).extracting(IrctcAccount::getId)
                .containsExactly(first.getId(), second.getId());
        assertThat(accounts.findFirstByUserIdExcludingStatus("u1", "deleted").orElseThrow().getId()).isEqualTo(first.getId());
        assertThat(accounts.findByUserId("u1")).hasSize(2);
        assertThat(accounts.findPrimaryByUserIdExcludingStatus("u1", "DELETED")).isPresent();
        assertThat(accounts.findFirstByUserIdAndStatus("u1", "active").orElseThrow().getId()).isEqualTo(first.getId());
        assertThat(accounts.findByIdAndUserIdExcludingStatus(first.getId(), "u2", "DELETED")).isEmpty();
        assertThat(accounts.findByIdAndUserIdExcludingStatus(first.getId(), "u1", "DELETED")).isPresent();
        assertThat(accounts.findByUserIdAndIrctcUserLogin("u1", "other_login")).isPresent();
        assertThat(accounts.findLinkedByIrctcUserLogin("RAIL_USER", "DELETED")).isPresent();
        assertThat(accounts.clearPrimaryForUser("u1")).isEqualTo(1);
        assertThat(accounts.findPrimaryByUserIdExcludingStatus("u1", "DELETED")).isEmpty();
        assertThat(accounts.countDistinctUsers()).isEqualTo(1);

        IrctcAccount reloaded = accounts.findById(second.getId()).orElseThrow();
        reloaded.setStatus("deleted");
        accounts.save(reloaded);
        assertThat(reloaded.getStatus()).isEqualTo("DELETED");
        assertThat(accounts.findLinkedByIrctcUserLogin("other_login", "DELETED")).isEmpty();
        assertThat(accounts.findByUserIdExcludingStatus("u1", "DELETED")).hasSize(1);
        assertThat(accounts.countByStatus()).hasSize(2);
        assertThat(accounts.searchForAdmin("deleted", null, 0, 10).totalElements()).isEqualTo(1);
        assertThat(accounts.searchForAdmin(null, "RAIL", 0, 10).totalElements()).isEqualTo(1);
        assertThat(accounts.searchForAdmin(null, null, 0, 10).totalElements()).isEqualTo(2);
        assertThat(accounts.searchForAdmin(null, "u1", 0, 1).content()).hasSize(1);
        assertThat(accounts.searchForAdmin(null, "_", 0, 10).totalElements()).isEqualTo(2);
        assertThat(accounts.searchForAdmin(null, "%", 0, 10).totalElements()).isZero();
    }

    @Test
    void duplicateUserLoginIsRejected() {
        accounts.save(account("u1", "rail_user"));
        assertThatThrownBy(() -> accounts.save(account("u1", "rail_user")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void oneActiveAccountPerLoginGloballyCaseInsensitive() {
        IrctcAccount a = accounts.save(account("u1", "Shared_Login"));
        assertThatThrownBy(() -> accounts.save(account("u2", "shared_login")))
                .isInstanceOf(DataIntegrityViolationException.class);

        a.setStatus("DELETED");
        accounts.save(a);
        IrctcAccount b = accounts.save(account("u2", "shared_login"));
        // a second deleted row for the same login is fine too (key is absent while deleted)
        IrctcAccount c = account("u3", "SHARED_LOGIN");
        c.setStatus("DELETED");
        accounts.save(c);

        // re-activating the deleted row now collides with b
        a.setStatus("ACTIVE");
        assertThatThrownBy(() -> accounts.save(a)).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(accounts.findLinkedByIrctcUserLogin("Shared_Login", "DELETED").orElseThrow().getId()).isEqualTo(b.getId());
    }
}
