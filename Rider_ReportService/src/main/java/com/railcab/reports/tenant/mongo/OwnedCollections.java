package com.railcab.reports.tenant.mongo;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.util.ClassUtils;

import com.railcab.reports.tenant.TenantOwned;

/**
 * Finds the Mongo collections that hold organization-owned records, so a query that names only a collection (no entity
 * class) is narrowed to the organization as well.
 */
final class OwnedCollections {

    private static final String BASE_PACKAGE = "com.railcab.reports";

    private OwnedCollections() {
    }

    /** Collection names of every {@code @Document} class that implements {@link TenantOwned}. */
    static Set<String> scan() {
        Set<String> names = ConcurrentHashMap.newKeySet();
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AssignableTypeFilter(TenantOwned.class));
        for (BeanDefinition definition : scanner.findCandidateComponents(BASE_PACKAGE)) {
            try {
                Class<?> type = ClassUtils.forName(definition.getBeanClassName(), OwnedCollections.class.getClassLoader());
                Document document = type.getAnnotation(Document.class);
                if (document != null) {
                    String name = !document.collection().isEmpty() ? document.collection() : document.value();
                    names.add(name.isEmpty() ? org.springframework.util.StringUtils.uncapitalize(type.getSimpleName()) : name);
                }
            } catch (ClassNotFoundException | LinkageError e) {
                throw new IllegalStateException("Cannot load " + definition.getBeanClassName(), e);
            }
        }
        return names;
    }
}
