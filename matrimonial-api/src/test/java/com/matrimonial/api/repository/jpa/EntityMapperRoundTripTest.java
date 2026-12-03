package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.support.PopulatedObjects;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every JPA entity mapper must carry a fully populated domain object to its entity and back unchanged, and map null to null.
 */
class EntityMapperRoundTripTest {

    @Test
    void everyMapperRoundTripsADomainObjectWithoutLosingFields() throws Exception {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false) {
            @Override
            protected boolean isCandidateComponent(org.springframework.beans.factory.annotation.AnnotatedBeanDefinition d) {
                return true; // package-private mappers are not "independent" candidates by default
            }
        };
        scanner.addIncludeFilter(new AnnotationTypeFilter(Component.class));
        List<String> failures = new ArrayList<>();
        int checked = 0;
        for (BeanDefinition def : scanner.findCandidateComponents("com.matrimonial.api.repository.jpa")) {
            Class<?> mapperType = Class.forName(def.getBeanClassName());
            Method toEntity = find(mapperType, "toEntity");
            Method toDomain = find(mapperType, "toDomain");
            if (toEntity == null || toDomain == null) continue;
            var ctor = mapperType.getDeclaredConstructor();
            ctor.setAccessible(true);
            toEntity.setAccessible(true);
            toDomain.setAccessible(true);
            Object mapper = ctor.newInstance();
            Object domain = PopulatedObjects.populated(toEntity.getParameterTypes()[0]);
            Object entity = toEntity.invoke(mapper, domain);
            Object back = toDomain.invoke(mapper, entity);
            assertThat(toEntity.invoke(mapper, new Object[]{null})).as(mapperType.getSimpleName() + " null to entity").isNull();
            assertThat(toDomain.invoke(mapper, new Object[]{null})).as(mapperType.getSimpleName() + " null to domain").isNull();
            if (!domain.equals(back)) failures.add(mapperType.getSimpleName() + ": " + domain + " != " + back);
            checked++;
        }
        assertThat(failures).isEmpty();
        assertThat(checked).isGreaterThan(30);
    }

    private static Method find(Class<?> type, String name) {
        for (Method m : type.getDeclaredMethods()) {
            if (m.getName().equals(name) && m.getParameterCount() == 1 && !m.isSynthetic()) return m;
        }
        return null;
    }
}
