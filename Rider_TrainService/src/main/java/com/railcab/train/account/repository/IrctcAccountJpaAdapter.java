package com.railcab.train.account.repository;

import com.railcab.train.persistence.TenantSpecifications;
import com.railcab.train.security.TenantAccess;
import com.railcab.train.account.persistence.IrctcAccount;
import com.railcab.train.common.PageResult;
import com.railcab.train.persistence.PageRequests;
import com.railcab.train.persistence.SearchPatterns;
import jakarta.persistence.criteria.Predicate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** JPA implementation of {@link IrctcAccountRepository}; active when {@code railcab.train.persistence.type=postgres}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.train.persistence", name = "type", havingValue = "postgres")
public class IrctcAccountJpaAdapter implements IrctcAccountRepository {

    /** Another organization's account looks absent. */
    private static final java.util.function.Predicate<IrctcAccount> VISIBLE = a -> TenantAccess.canSee(a.getTenantId());

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt", "id");

    private final IrctcAccountJpaRepository jpa;

    /**
     * Creates the adapter.
     *
     * @param jpa the Spring Data repository
     */
    public IrctcAccountJpaAdapter(IrctcAccountJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public IrctcAccount save(IrctcAccount account) {
        if (account.getId() == null && account.getTenantId() == null) {
            account.setTenantId(TenantAccess.stamp());
        }
        return jpa.save(account);
    }

    @Override
    public Optional<IrctcAccount> findById(Long id) {
        return jpa.findById(id).filter(VISIBLE);
    }

    @Override
    public List<IrctcAccount> findByUserId(String userId) {
        return jpa.findByUserId(userId).stream().filter(VISIBLE).toList();
    }

    @Override
    public List<IrctcAccount> findByUserIdExcludingStatus(String userId, String excludedStatus) {
        return jpa.findByUserIdExcludingStatus(userId, SearchPatterns.upper(excludedStatus)).stream().filter(VISIBLE).toList();
    }

    @Override
    public Optional<IrctcAccount> findFirstByUserIdExcludingStatus(String userId, String excludedStatus) {
        return jpa.findByUserIdExcludingStatus(userId, SearchPatterns.upper(excludedStatus)).stream().filter(VISIBLE).findFirst();
    }

    @Override
    public Optional<IrctcAccount> findPrimaryByUserIdExcludingStatus(String userId, String excludedStatus) {
        return jpa.findPrimaryExcludingStatus(userId, SearchPatterns.upper(excludedStatus)).filter(VISIBLE);
    }

    @Override
    public Optional<IrctcAccount> findByIdAndUserIdExcludingStatus(Long id, String userId, String excludedStatus) {
        return jpa.findByIdAndUserIdExcludingStatus(id, userId, SearchPatterns.upper(excludedStatus)).filter(VISIBLE);
    }

    @Override
    public Optional<IrctcAccount> findFirstByUserIdAndStatus(String userId, String status) {
        return jpa.findFirstByUserIdAndStatus(userId, SearchPatterns.upper(status)).filter(VISIBLE);
    }

    @Override
    public Optional<IrctcAccount> findByUserIdAndIrctcUserLogin(String userId, String irctcUserLogin) {
        return jpa.findByUserIdAndIrctcUserLogin(userId, irctcUserLogin).filter(VISIBLE);
    }

    @Override
    public Optional<IrctcAccount> findLinkedByIrctcUserLogin(String irctcUserLogin, String deletedStatus) {
        return jpa.findLinkedByLogin(irctcUserLogin, SearchPatterns.upper(deletedStatus));
    }

    @Override
    public int clearPrimaryForUser(String userId) {
        return jpa.clearPrimaryForUser(userId);
    }

    @Override
    public long countDistinctUsers() {
        return jpa.countDistinctUsers();
    }

    @Override
    public PageResult<IrctcAccount> searchForAdmin(String status, String search, int page, int size) {
        String statusCode = status == null || status.isBlank() ? null : SearchPatterns.upper(status);
        String pattern = SearchPatterns.contains(search);
        Specification<IrctcAccount> spec = (root, query, cb) -> {
            List<Predicate> all = new ArrayList<>();
            all.add(TenantSpecifications.visible(root, cb));
            if (statusCode != null) {
                all.add(cb.equal(cb.upper(root.<String>get("status")), statusCode));
            }
            if (pattern != null) {
                all.add(cb.or(
                        cb.like(cb.lower(root.<String>get("irctcUserLogin")), pattern, SearchPatterns.ESCAPE),
                        cb.like(cb.lower(root.<String>get("userId")), pattern, SearchPatterns.ESCAPE)));
            }
            return cb.and(all.toArray(new Predicate[0]));
        };
        return PageResult.from(jpa.findAll(spec, PageRequests.of(page, size, NEWEST_FIRST)));
    }

    @Override
    public List<IrctcAccountStatusCountRow> countByStatus() {
        return jpa.countByStatus();
    }
}
