package com.matrimonial.api.repository.mapper;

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
 * Every Mongo mapper must carry a fully populated domain object to its document and back unchanged, and map null to null.
 */
class DocumentMapperRoundTripTest {

    @Test
    void everyMapperRoundTripsADomainObjectWithoutLosingFields() throws Exception {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(Component.class));
        List<String> failures = new ArrayList<>();
        int checked = 0;
        for (BeanDefinition def : scanner.findCandidateComponents("com.matrimonial.api.repository.mapper")) {
            Class<?> mapperType = Class.forName(def.getBeanClassName());
            Method toDocument = find(mapperType, "toDocument");
            Method toDomain = find(mapperType, "toDomain");
            if (toDocument == null || toDomain == null) continue;
            Object mapper = mapperType.getDeclaredConstructor().newInstance();
            Object domain = PopulatedObjects.populated(toDocument.getParameterTypes()[0]);
            Object document = toDocument.invoke(mapper, domain);
            Object back = toDomain.invoke(mapper, document);
            assertThat(toDocument.invoke(mapper, new Object[]{null})).as(mapperType.getSimpleName() + " null to document").isNull();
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
