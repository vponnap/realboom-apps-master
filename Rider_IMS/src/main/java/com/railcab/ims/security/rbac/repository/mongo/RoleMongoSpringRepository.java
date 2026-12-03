package com.railcab.ims.security.rbac.repository.mongo;

import java.util.Optional;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.railcab.ims.security.rbac.persistence.mongo.RoleDocument;

interface RoleMongoSpringRepository extends MongoRepository<RoleDocument, String> {
    Optional<RoleDocument> findByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCase(String code);
}
