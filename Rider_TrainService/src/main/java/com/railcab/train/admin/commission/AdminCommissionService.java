package com.railcab.train.admin.commission;

import com.railcab.train.config.TrainMoneyProperties;
import com.railcab.train.common.money.Money;
import com.railcab.train.common.money.Amounts;
import com.railcab.train.commission.persistence.TrainClassCommissionCurrencies;
import com.railcab.train.security.TenantAccess;
import com.railcab.train.admin.commission.dto.CreateTrainClassCommissionRequest;
import com.railcab.train.admin.commission.dto.TrainClassCommissionItem;
import com.railcab.train.admin.commission.dto.UpdateTrainClassCommissionRequest;
import com.railcab.train.commission.persistence.TrainClassCommission;
import com.railcab.train.commission.repository.TrainClassCommissionRepository;
import com.railcab.train.common.TrainException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

/** Implements {@link AdminCommissionUseCase}; enforces the per-class commission cap. */
@Service
public class AdminCommissionService implements AdminCommissionUseCase {

    private final TrainClassCommissionRepository commissions;
    private final TrainMoneyProperties money;

    /**
     * @param commissions commission rule port
     * @param money       the deployment's currency (railcab.train.currency): a flat commission is in it
     */
    public AdminCommissionService(TrainClassCommissionRepository commissions, TrainMoneyProperties money) {
        this.commissions = commissions;
        this.money = money;
    }

    @Override
    public List<TrainClassCommissionItem> list() {
        return commissions.findAllOrderByClassCode().stream().map(AdminCommissionService::toItem).toList();
    }

    @Override
    @Transactional
    public TrainClassCommissionItem create(CreateTrainClassCommissionRequest request, String actor) {
        String type = request.commission_type().toLowerCase(Locale.ROOT);
        BigDecimal value = storedValue(type, request.commission_value(), request.commission_amount(), HttpStatus.BAD_REQUEST);
        if (value == null) {
            throw new TrainException(TrainClassCommissionCurrencies.isPercentage(type)
                    ? "commission_value is required for a percentage commission"
                    : "commission_amount is required for a flat commission", HttpStatus.BAD_REQUEST);
        }
        requireWithinCap(request.class_code(), value, HttpStatus.BAD_REQUEST);
        if (commissions.existsByClassCode(request.class_code())) {
            throw TrainException.conflict("Class code already exists");
        }
        TrainClassCommission entity = new TrainClassCommission();
        entity.setClassCode(request.class_code());
        entity.setCommissionType(type);
        entity.setCommissionValue(value);
        entity.setDescription(request.description());
        entity.setCreatedBy(actor);
        entity.setUpdatedBy(actor);
        return toItem(commissions.save(entity));
    }

    @Override
    @Transactional
    public void update(Long id, UpdateTrainClassCommissionRequest request, String actor) {
        TrainClassCommission entity = commissions.findById(id).orElseThrow(() -> TrainException.notFound("Not found"));
        requireOwnScope(entity);
        String type = request.commission_type() != null ? request.commission_type().toLowerCase(Locale.ROOT)
                : entity.getCommissionType();
        BigDecimal value = storedValue(type, request.commission_value(), request.commission_amount(),
                HttpStatus.UNPROCESSABLE_ENTITY);
        if (value != null) {
            requireWithinCap(entity.getClassCode(), value, HttpStatus.UNPROCESSABLE_ENTITY);
            entity.setCommissionValue(value);
        }
        if (request.commission_type() != null) {
            entity.setCommissionType(type);
        }
        if (request.description() != null) {
            entity.setDescription(request.description());
        }
        if (request.reason() != null && !request.reason().isBlank()) {
            entity.setLastChangeReason(request.reason().trim());
        }
        entity.setUpdatedBy(actor);
        commissions.save(entity);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        TrainClassCommission entity = commissions.findById(id).orElseThrow(() -> TrainException.notFound("Not found"));
        requireOwnScope(entity);
        commissions.deleteById(id);
    }

    /**
     * A caller with an organization changes only its organization's own rates; a caller without one changes only the
     * shared rates. Another scope's rate is visible (shared) but not changeable here.
     */
    private static void requireOwnScope(TrainClassCommission entity) {
        String owner = entity.getTenantId();
        String caller = TenantAccess.stamp();
        if (!java.util.Objects.equals(owner, caller)) {
            throw new TrainException("This commission rate belongs to a different scope and cannot be changed here",
                    HttpStatus.FORBIDDEN);
        }
    }

    /**
     * Per IRCTC, AC classes cap at 40 and non-AC classes at 20; unknown classes have no cap.
     *
     * @param classCode IRCTC class code
     * @return the cap, or null when the class is not capped
     */
    static Integer capFor(String classCode) {
        if (AdminCommissionConstants.AC_CLASSES.contains(classCode)) {
            return AdminCommissionConstants.AC_CAP;
        }
        if (AdminCommissionConstants.NON_AC_CLASSES.contains(classCode)) {
            return AdminCommissionConstants.NON_AC_CAP;
        }
        return null;
    }

    private static void requireWithinCap(String classCode, BigDecimal value, HttpStatus failureStatus) {
        Integer cap = capFor(classCode);
        if (cap != null && value.compareTo(BigDecimal.valueOf(cap)) > 0) {
            throw new TrainException("commission_value cannot exceed " + cap + " for " + classCode + " class", failureStatus);
        }
    }

    /**
     * The value to store (commission_value column) for a request: the percentage for a percentage commission; for a
     * flat one the amount, which must be in the deployment's currency, or (legacy) a bare commission_value read in it.
     *
     * @return the value, or null when the request carries none
     */
    private BigDecimal storedValue(String type, BigDecimal percent, Money amount, HttpStatus failureStatus) {
        if (TrainClassCommissionCurrencies.isPercentage(type)) {
            if (amount != null) {
                throw new TrainException("A percentage commission takes commission_value, not commission_amount", failureStatus);
            }
            return percent;
        }
        if (amount == null) {
            return percent;
        }
        if (!amount.code().equalsIgnoreCase(money.getCurrency())) {
            throw new TrainException("commission_amount must be in " + money.getCurrency(), failureStatus);
        }
        if (amount.value().signum() < 0) {
            throw new TrainException("commission_amount must not be negative", failureStatus);
        }
        return amount.value();
    }

    /** Percentage commissions answer commission_value, flat ones commission_amount {code, value}; the other is null. */
    private static TrainClassCommissionItem toItem(TrainClassCommission entity) {
        boolean percentage = TrainClassCommissionCurrencies.isPercentage(entity.getCommissionType());
        return new TrainClassCommissionItem(entity.getId(), entity.getClassCode(), entity.getCommissionType(),
                percentage ? entity.getCommissionValue() : null,
                percentage ? null : Amounts.of(entity.getCommissionValue(), entity.getCommissionValueCurrency()),
                entity.getDescription(), entity.getUpdatedAt() != null ? entity.getUpdatedAt().toString() : null);
    }
}
