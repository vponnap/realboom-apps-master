package com.railcab.train.account.repository.mongo;

import com.railcab.train.account.persistence.mongo.IrctcAccountDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

/** Spring Data repository behind {@link IrctcAccountMongoAdapter}. */
interface IrctcAccountMongoSpringRepository extends MongoRepository<IrctcAccountDocument, Long> {
}
