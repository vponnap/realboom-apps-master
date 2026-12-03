package com.railcab.ims.security.rbac.repository.mongo;

import java.util.List;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.railcab.ims.security.rbac.persistence.mongo.RoleAssignmentDocument;

interface RoleAssignmentMongoSpringRepository extends MongoRepository<RoleAssignmentDocument, String> {
    List<RoleAssignmentDocument> findByUserId(String userId);
}
