package com.railcab.ims.valuation.repository.mongo;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.railcab.ims.valuation.persistence.mongo.CostMethodPolicyDocument;

interface CostMethodPolicyMongoSpringRepository extends MongoRepository<CostMethodPolicyDocument, String> {
}
