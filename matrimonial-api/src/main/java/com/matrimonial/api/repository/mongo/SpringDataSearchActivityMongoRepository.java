package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.SearchActivityDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

interface SpringDataSearchActivityMongoRepository extends MongoRepository<SearchActivityDocument, String> {
    long countByProfileIdAndSearchedAtGreaterThanEqualAndSearchedAtLessThan(String profileId, java.time.Instant from, java.time.Instant to);
}
