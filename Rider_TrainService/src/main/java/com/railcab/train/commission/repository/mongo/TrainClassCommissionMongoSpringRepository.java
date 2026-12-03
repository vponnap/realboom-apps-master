package com.railcab.train.commission.repository.mongo;

import com.railcab.train.commission.persistence.mongo.TrainClassCommissionDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

/** Spring Data repository behind {@link TrainClassCommissionMongoAdapter}. */
interface TrainClassCommissionMongoSpringRepository extends MongoRepository<TrainClassCommissionDocument, Long> {
}
