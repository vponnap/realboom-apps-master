package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.DeviceTokenDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

interface SpringDataDeviceTokenMongoRepository extends MongoRepository<DeviceTokenDocument, String> {
    List<DeviceTokenDocument> findByUserId(String userId);
    Optional<DeviceTokenDocument> findByUserIdAndToken(String userId, String token);
    void deleteByUserIdAndToken(String userId, String token);
}
