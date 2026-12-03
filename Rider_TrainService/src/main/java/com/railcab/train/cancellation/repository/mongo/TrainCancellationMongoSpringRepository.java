package com.railcab.train.cancellation.repository.mongo;

import com.railcab.train.cancellation.persistence.mongo.TrainCancellationDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

/** Spring Data repository behind {@link TrainCancellationMongoAdapter}. */
interface TrainCancellationMongoSpringRepository extends MongoRepository<TrainCancellationDocument, Long> {
}
