package com.railcab.train.traveluser.repository.mongo;

import com.railcab.train.traveluser.persistence.mongo.TravelUserDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

/** Spring Data repository behind {@link TravelUserMongoAdapter}. */
interface TravelUserMongoSpringRepository extends MongoRepository<TravelUserDocument, Long> {
}
