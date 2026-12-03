package com.railcab.uam.bootstrap;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * Reads the full permission catalog from the classpath JSON resource so it can be seeded into
 * the database on startup (see {@link UamBootstrapRunner}) instead of living as a hardcoded
 * Java list — makes it easy to review/extend the full set of permissions in one place.
 *
 * <p>Loads {@code privilege.json} -- the single source of truth for both UAM's Permission catalog
 * and the ApiGateway's own path-based authorization (each entry's {@code privilegeId} is embedded
 * into a user's JWT at login, see JwtService).
 */
@Slf4j
@Component
public class PermissionCatalogLoader {

    private final ObjectMapper objectMapper;

    public PermissionCatalogLoader(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public List<PermissionCatalogEntry> load() {
        try (InputStream stream = new ClassPathResource(BootstrapRoleConstants.CATALOG_RESOURCE).getInputStream()) {
            return objectMapper.readValue(stream, objectMapper.getTypeFactory()
                    .constructCollectionType(List.class, PermissionCatalogEntry.class));
        } catch (IOException e) {
            log.error("Failed to load {} from classpath; no permissions will be seeded", BootstrapRoleConstants.CATALOG_RESOURCE, e);
            return List.of();
        }
    }
}
