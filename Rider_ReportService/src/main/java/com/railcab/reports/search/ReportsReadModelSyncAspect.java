package com.railcab.reports.search;

import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Calls {@link ReportsReadModelSync} after a relational adapter has saved or updated a record. Ordered ahead of the
 * transaction advice, so it runs after the transaction has committed and indexes only data that is really stored.
 */
@Aspect
@Component
@Order(Ordered.LOWEST_PRECEDENCE - 10)
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "jpa")
public class ReportsReadModelSyncAspect {

    private final ReportsReadModelSync readModelSync;

    public ReportsReadModelSyncAspect(ReportsReadModelSync readModelSync) {
        this.readModelSync = readModelSync;
    }

    @AfterReturning(
            pointcut = "execution(public * com.railcab.reports..repository.jpa.*JpaRepositoryAdapter.*(..)) "
                    + "&& (execution(* save(..)) || execution(* create(..)) || execution(* update*(..)))",
            returning = "result")
    public void afterWrite(Object result) {
        if (result != null) {
            readModelSync.onSaved(result);
        }
    }
}
