package com.matrimonial.api.repository.mongo;

import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.repository.Query;

import java.lang.reflect.Method;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guards the analytics range queries against a failure the mocked service tests cannot see.
 *
 * <p>Spring Data Mongo builds one {@code Criteria} per property, so a derived method name with two
 * conditions on the same field - {@code findByCreatedAtGreaterThanEqualAndCreatedAtLessThan} -
 * compiles, starts, and then throws {@code InvalidMongoDbApiUsageException} the first time it is
 * actually called. The JPA backend accepts exactly the same name, so nothing fails on MySQL either.
 * Every one of these methods must therefore carry an explicit {@link Query} filter.
 *
 * <p>The real fix would be an integration test against a live Mongo, which this project has no
 * infrastructure for; this at least makes the specific mistake impossible to reintroduce.
 */
class MongoAnalyticsQueryDerivationTest {

    private static final List<Class<?>> REPOSITORIES = List.of(
            SpringDataUserMongoRepository.class,
            SpringDataProfileMongoRepository.class,
            SpringDataInterestMongoRepository.class,
            SpringDataMutualMatchMongoRepository.class,
            SpringDataMessageMongoRepository.class,
            SpringDataPaymentTransactionMongoRepository.class,
            SpringDataRefundMongoRepository.class,
            SpringDataReportMongoRepository.class,
            SpringDataAuditLogMongoRepository.class);

    @Test
    void everyAnalyticsRangeQueryIsAnExplicitFilterRatherThanADerivedName() {
        for (Class<?> repository : REPOSITORIES) {
            List<Method> rangeMethods = java.util.Arrays.stream(repository.getDeclaredMethods())
                    .filter(this::takesTwoInstants)
                    .toList();

            assertThat(rangeMethods)
                    .as("%s should expose exactly one (from, to) analytics query", repository.getSimpleName())
                    .hasSize(1);

            Method method = rangeMethods.get(0);
            assertThat(method.getAnnotation(Query.class))
                    .as("%s.%s must carry an explicit @Query - a derived two-condition name on one "
                            + "field throws InvalidMongoDbApiUsageException at call time",
                            repository.getSimpleName(), method.getName())
                    .isNotNull();
        }
    }

    @Test
    void thoseFiltersAreHalfOpenSoAdjacentBucketsNeverDoubleCount() {
        for (Class<?> repository : REPOSITORIES) {
            Method method = java.util.Arrays.stream(repository.getDeclaredMethods())
                    .filter(this::takesTwoInstants)
                    .findFirst()
                    .orElseThrow();
            String filter = method.getAnnotation(Query.class).value();

            assertThat(filter)
                    .as("%s.%s must be inclusive at the start", repository.getSimpleName(), method.getName())
                    .contains("$gte");
            assertThat(filter)
                    .as("%s.%s must be exclusive at the end - $lte would count a row on the bucket "
                            + "boundary in both buckets", repository.getSimpleName(), method.getName())
                    .contains("$lt:")
                    .doesNotContain("$lte");
        }
    }

    private boolean takesTwoInstants(Method method) {
        Class<?>[] parameters = method.getParameterTypes();
        return parameters.length == 2 && parameters[0] == Instant.class && parameters[1] == Instant.class;
    }
}
