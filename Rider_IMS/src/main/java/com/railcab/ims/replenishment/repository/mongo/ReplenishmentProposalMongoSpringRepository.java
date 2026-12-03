package com.railcab.ims.replenishment.repository.mongo;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.railcab.ims.replenishment.persistence.mongo.ReplenishmentProposalDocument;

interface ReplenishmentProposalMongoSpringRepository extends MongoRepository<ReplenishmentProposalDocument, String> {
}
