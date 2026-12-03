package com.railcab.train.account;

import com.railcab.train.account.repository.IrctcAccountRepository;
import com.railcab.train.account.persistence.IrctcAccount;
import com.railcab.train.common.TrainException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * The database writes of the account feature, kept apart from {@link IrctcAccountsService} so that
 * the transaction wraps only DB work and never an IRCTC call. Every lookup is by id AND user id.
 */
@Component
public class IrctcAccountWriter {

    private final IrctcAccountRepository accounts;

    /**
     * Creates the writer.
     *
     * @param accounts account port
     */
    public IrctcAccountWriter(IrctcAccountRepository accounts) {
        this.accounts = accounts;
    }

    /**
     * Links a login to a user: re-activates the user's own DELETED row for that login if there is one,
     * otherwise inserts a new row. The first account becomes primary.
     *
     * @param userId   the UAM user id
     * @param login    the IRCTC login (trimmed)
     * @param primary  whether the caller asked for primary
     * @return the saved account
     * @throws TrainException 409 when the user already has an active row for that login
     * @throws org.springframework.dao.DataIntegrityViolationException when another user linked the login concurrently
     */
    @Transactional
    public IrctcAccount link(String userId, String login, boolean primary) {
        Optional<IrctcAccount> existing = accounts.findByUserIdAndIrctcUserLogin(userId, login);
        if (existing.isPresent() && !IrctcAccountConstants.STATUS_DELETED.equalsIgnoreCase(existing.get().getStatus())) {
            throw TrainException.conflict("This IRCTC account is already linked");
        }
        boolean hasPrimary = accounts.findPrimaryByUserIdExcludingStatus(userId, IrctcAccountConstants.STATUS_DELETED).isPresent();
        boolean shouldBePrimary = primary || !hasPrimary;
        if (shouldBePrimary && hasPrimary) {
            accounts.clearPrimaryForUser(userId);
        }
        IrctcAccount account = existing.orElseGet(() -> {
            IrctcAccount created = new IrctcAccount();
            created.setUserId(userId);
            created.setIrctcUserLogin(login);
            created.setCreatedBy(userId);
            return created;
        });
        account.setStatus(IrctcAccountConstants.STATUS_ACTIVE);
        account.setIsPrimary(shouldBePrimary);
        account.setUpdatedBy(userId);
        return accounts.save(account);
    }

    /**
     * Applies a patch to the caller's account.
     *
     * @param userId    the UAM user id
     * @param accountId account id
     * @param newLogin  new login, or null to keep
     * @param isPrimary requested primary flag, or null to keep
     * @return the saved account
     * @throws TrainException 404 when the account is not the caller's, 400 when demoting the primary
     */
    @Transactional
    public IrctcAccount update(String userId, Long accountId, String newLogin, Boolean isPrimary) {
        IrctcAccount account = accounts.findByIdAndUserIdExcludingStatus(accountId, userId, IrctcAccountConstants.STATUS_DELETED)
                .orElseThrow(() -> TrainException.notFound("IRCTC account not found"));
        if (Boolean.FALSE.equals(isPrimary) && Boolean.TRUE.equals(account.getIsPrimary())) {
            throw new TrainException("Cannot remove primary status - set another account as primary first");
        }
        if (newLogin != null) {
            account.setIrctcUserLogin(newLogin);
        }
        if (Boolean.TRUE.equals(isPrimary)) {
            accounts.clearPrimaryForUser(userId);
            account.setIsPrimary(true);
        }
        account.setUpdatedBy(userId);
        return accounts.save(account);
    }

    /**
     * Soft-deletes the caller's account.
     *
     * @param userId    the UAM user id
     * @param accountId account id
     * @throws TrainException 404 when the account is not the caller's
     */
    @Transactional
    public void softDelete(String userId, Long accountId) {
        IrctcAccount account = accounts.findByIdAndUserIdExcludingStatus(accountId, userId, IrctcAccountConstants.STATUS_DELETED)
                .orElseThrow(() -> TrainException.notFound("IRCTC account not found"));
        account.setStatus(IrctcAccountConstants.STATUS_DELETED);
        account.setIsPrimary(false);
        account.setUpdatedBy(userId);
        accounts.save(account);
    }
}
