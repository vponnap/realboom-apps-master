package com.railcab.reports.generation.storage.file.repository.mongo;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Repository;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.storage.file.model.FileUploadMetadata;
import com.railcab.reports.generation.storage.file.repository.FileUploadMetadataRepository;
import com.railcab.reports.mongo.ReportsMongoTemplate;

@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
public class FileUploadMetadataMongoRepositoryAdapter implements FileUploadMetadataRepository {

    private final ReportsMongoTemplate<FileUploadMetadata> mongoTemplate;

    public FileUploadMetadataMongoRepositoryAdapter(ReportsMongoTemplate<FileUploadMetadata> mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public FileUploadMetadata save(FileUploadMetadata metadata) {
        return mongoTemplate.createRecord(metadata);
    }

    @Override
    public Optional<FileUploadMetadata> findByFileName(String fileName) {
        Criteria criteria = Criteria.where(ReportsConstants.FIELD_FILE_NAME).is(fileName);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(FileUploadMetadata.class, criteria));
    }

    @Override
    public List<FileUploadMetadata> findAllByCommunicationChannelIn(List<String> channels) {
        Criteria criteria = Criteria.where(ReportsConstants.FIELD_COMM_CHANNEL).in(channels);
        return mongoTemplate.findAllWithCriteria(FileUploadMetadata.class, criteria);
    }

    @Override
    public Optional<FileUploadMetadata> findByProductNameAndFileName(String productName, String fileName) {
        Criteria criteria = Criteria.where(ReportsConstants.PRODUCTNAME).is(productName)
                .and(ReportsConstants.FILE_NAME).is(fileName);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(FileUploadMetadata.class, criteria));
    }

    @Override
    public Optional<FileUploadMetadata> findByProductName(String productName) {
        Criteria criteria = Criteria.where(ReportsConstants.PRODUCT_NAME).is(productName);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(FileUploadMetadata.class, criteria));
    }
}
