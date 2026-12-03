package com.railcab.ims.security.rbac.repository.mongo;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.railcab.ims.security.rbac.persistence.mongo.ElectronicSignatureDocument;

interface ElectronicSignatureMongoSpringRepository extends MongoRepository<ElectronicSignatureDocument, String> {
}
