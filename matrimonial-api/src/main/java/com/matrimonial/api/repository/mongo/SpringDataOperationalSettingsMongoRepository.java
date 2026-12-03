package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.OperationalSettingsDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

interface SpringDataOperationalSettingsMongoRepository extends MongoRepository<OperationalSettingsDocument, String> {
}
