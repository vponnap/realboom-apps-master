package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.repository.document.PlatformConfigOptionDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

interface SpringDataPlatformConfigOptionMongoRepository extends MongoRepository<PlatformConfigOptionDocument, String> {
    List<PlatformConfigOptionDocument> findByCategory(DomainEnums.ConfigCategory category);
    List<PlatformConfigOptionDocument> findByCategoryAndActiveTrue(DomainEnums.ConfigCategory category);
    boolean existsByCategoryAndValueIgnoreCase(DomainEnums.ConfigCategory category, String value);
}
