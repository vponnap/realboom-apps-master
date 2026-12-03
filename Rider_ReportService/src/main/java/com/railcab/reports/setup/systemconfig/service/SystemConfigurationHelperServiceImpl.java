package com.railcab.reports.setup.systemconfig.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.SftpException;
import com.railcab.reports.constants.EnumHelper.*;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.datasources.dto.MongoDataResponse;
import com.railcab.reports.datasources.factory.DataSourceFactory;
import com.railcab.reports.datasources.factory.UnifiedDataSourceClient;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.setup.customfield.dto.CustomFieldConfigData;
import com.railcab.reports.setup.customfield.dto.ExcelParseError;
import com.railcab.reports.setup.customfield.dto.ExcelParseResult;
import com.railcab.reports.setup.customfield.dto.FieldMeta;
import com.railcab.reports.datasources.exception.UnsupportedProviderException;
import com.railcab.reports.exceptions.ServiceOperationException;
import com.railcab.reports.exceptions.ValidationException;
import com.railcab.reports.notification.exception.MailValidationException;
import com.railcab.reports.generation.storage.exception.StorageValidationException;
import com.railcab.reports.generation.storage.file.model.FileUploadMetadata;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.systemconfig.model.TempStorage;
import com.railcab.reports.setup.systemconfig.repository.TempStorageRepository;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.datasources.model.DatabaseConfig;
import com.railcab.reports.generation.storage.file.model.FileStorageInfo;
import com.railcab.reports.notification.model.MailConfig;
import com.railcab.reports.setup.templateconfig.service.TemplateConfigServiceHelperImpl;
import com.railcab.reports.util.security.AESUtil;
import jakarta.mail.*;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class SystemConfigurationHelperServiceImpl {

    private static final Set<String> NON_VERSIONED_FIELDS = Set.of(ReportsConstants.FIELD_ID, ReportsConstants.IDWITHOUTUNDESCRORE, ReportsConstants.FIELD_CREATED_AT, ReportsConstants.FIELD_LAST_MODIFIED_AT, ReportsConstants.FIELD_VERSION, ReportsConstants.FIELD_DESCRIPTION);
    private final ObjectMapper objectMapper;
    private final AESUtil aesUtil;
    private final TempStorageRepository tempStorageRepository;
    private final com.railcab.reports.setup.templateconfig.repository.TemplateConfigRepository templateConfigRepository;
    private final DataSourceFactory reportDatabaseFactory;
    private final com.railcab.reports.generation.storage.file.repository.FileUploadMetadataRepository fileUploadMetadataRepository;

    public String fetchAesKeyFromTempStorage(String updEncryptionIndex) {
        TempStorage temp = tempStorageRepository.findById(updEncryptionIndex).orElse(null);
        if (temp == null) {
            throw new IllegalStateException(ReportsConstants.ERR_ENCRYPTION_KEY_EXPIRED);
        }
        if (temp.getKvObj() == null || !temp.getKvObj().containsKey(ReportsConstants.FIELD_AES_KEY)) {
            throw new IllegalStateException(ReportsConstants.ERR_AES_KEY_NOT_FOUND);
        }
        return temp.getKvObj().get(ReportsConstants.FIELD_AES_KEY).toString();
    }

    public SystemConfiguration encryptSensitiveFields(SystemConfiguration config, String updEncryptionIndex) throws Exception {
        String aesKey = fetchAesKeyFromTempStorage(updEncryptionIndex);
        if (aesKey == null) {
            throw new IllegalArgumentException(ReportsConstants.ERR_AES_KEY_REQUIRED_ENCRYPT);
        }
        // ---------- File Storage ----------
        if (config.getFileStorageInfo() != null) {
            for (FileStorageInfo storage : config.getFileStorageInfo()) {
                if (storage.getAccessKeyId() != null) {
                    storage.setAccessKeyId(aesUtil.encryptdataReq(storage.getAccessKeyId(), aesKey));
                }
                if (storage.getSecretKey() != null) {
                    storage.setSecretKey(aesUtil.encryptdataReq(storage.getSecretKey(), aesKey));
                }
                if (storage.getSftpPassword() != null) {
                    storage.setSftpPassword(aesUtil.encryptdataReq(storage.getSftpPassword(), aesKey));
                }
            }
        }
        // ---------- Mail ----------
//		if (config.getMailConfig() != null && config.getMailConfig().getPassword() != null) {
//
//			config.getMailConfig().setPassword(aesUtil.encryptdataReq(config.getMailConfig().getPassword(), aesKey));
//		}
        // ---------- Database ----------
        if (config.getDatabaseConfig() != null) {

            if (config.getDatabaseConfig().getDatabaseUri() != null) {
                config.getDatabaseConfig().setDatabaseUri(aesUtil.encryptdataReq(config.getDatabaseConfig().getDatabaseUri(), aesKey));
            }
            if (config.getDatabaseConfig().getKeyStorePassword() != null) {
                config.getDatabaseConfig().setKeyStorePassword(aesUtil.encryptdataReq(config.getDatabaseConfig().getKeyStorePassword(), aesKey));
            }
        }
        // ---------- Root AES key (self-protection) ----------
        if (config.getAesKey() != null) {
            config.setAesKey(aesUtil.encryptdataReq(config.getAesKey(), aesKey));
        }
        return config;
    }

    public SystemConfiguration decryptSensitiveFields(SystemConfiguration config, String updEncryptionIndex) throws Exception {
        try {
            String aesKey = fetchAesKeyFromTempStorage(updEncryptionIndex);
            log.info(ReportsConstants.LOG_DECRYPT_START, config.getProductName(), updEncryptionIndex);
            if (aesKey == null) {
                throw new IllegalArgumentException(ReportsConstants.ERR_AES_KEY_NULL_PREFIX + updEncryptionIndex);
            }
            // File Storage
            if (config.getFileStorageInfo() != null) {
                for (FileStorageInfo storage : config.getFileStorageInfo()) {
                    if (storage.getAccessKeyId() != null && !storage.getAccessKeyId().isBlank()) {
                        log.info(ReportsConstants.LOG_DECRYPT_STORAGE_ACCESS_KEY);
                        storage.setAccessKeyId(safeDecrypt(storage.getAccessKeyId(), aesKey, ReportsConstants.FIELD_STORAGE_ACCESS_KEY));
                    }
                    if (storage.getSecretKey() != null && !storage.getSecretKey().isBlank()) {
                        log.info(ReportsConstants.LOG_DECRYPT_STORAGE_SECRET_KEY);
                        storage.setSecretKey(safeDecrypt(storage.getSecretKey(), aesKey, ReportsConstants.FIELD_STORAGE_SECRET_KEY));
                    }
                    if (storage.getSftpPassword() != null && !storage.getSftpPassword().isBlank()) {
                        log.info(ReportsConstants.LOG_DECRYPT_STORAGE_SFTP_PASSWORD);
                        storage.setSftpPassword(safeDecrypt(storage.getSftpPassword(), aesKey, ReportsConstants.FIELD_STORAGE_SFTP_PASSWORD));
                    }
                }
            }
            // Mail
//	        if (config.getMailConfig() != null &&
//	            config.getMailConfig().getPassword() != null &&
//	            !config.getMailConfig().getPassword().isBlank()) {
//	            log.info(ReportsConstants.LOG_DECRYPT_MAIL_PASSWORD);
//	            config.getMailConfig().setPassword(
//	                safeDecrypt(config.getMailConfig().getPassword(), aesKey, ReportsConstants.FIELD_MAIL_PASSWORD)
//	            );
//	        }
            // Database
            if (config.getDatabaseConfig() != null) {
                if (config.getDatabaseConfig().getDatabaseUri() != null && !config.getDatabaseConfig().getDatabaseUri().isBlank()) {
                    log.info(ReportsConstants.LOG_DECRYPT_DB_URI);
                    config.getDatabaseConfig().setDatabaseUri(safeDecrypt(config.getDatabaseConfig().getDatabaseUri(), aesKey, ReportsConstants.FIELD_DB_URI));
                }
                if (config.getDatabaseConfig().getKeyStorePassword() != null && !config.getDatabaseConfig().getKeyStorePassword().isBlank()) {
                    log.info(ReportsConstants.LOG_DECRYPT_DB_KEYSTORE_PASSWORD);
                    config.getDatabaseConfig().setKeyStorePassword(safeDecrypt(config.getDatabaseConfig().getKeyStorePassword(), aesKey, ReportsConstants.FIELD_DB_KEYSTORE_PASSWORD));
                }
            }
            // Root AES key
            if (config.getAesKey() != null && !config.getAesKey().isBlank()) {
                log.info(ReportsConstants.LOG_DECRYPT_ROOT_AES_KEY);
                config.setAesKey(safeDecrypt(config.getAesKey(), aesKey, ReportsConstants.FIELD_ROOT_AES_KEY));
            }
            log.info(ReportsConstants.LOG_DECRYPT_COMPLETED, config.getProductName());
            return config;
        } catch (Exception ex) {
            log.error(ReportsConstants.LOG_DECRYPT_FAILED);
            log.error(ReportsConstants.LOG_DECRYPT_PRODUCT, config.getProductName());
            log.error(ReportsConstants.LOG_DECRYPT_ENCRYPTION_INDEX, updEncryptionIndex);
            log.error(ReportsConstants.LOG_DECRYPT_EXCEPTION_TYPE, ex.getClass().getName());
            log.error(ReportsConstants.LOG_DECRYPT_EXCEPTION_MSG, ex.getMessage(), ex);
            throw ex;
        }
    }

    public void mergeMissingFields(SystemConfiguration existing, SystemConfiguration incoming) {
        if (existing == null || incoming == null) {
            return;
        }
        // -------- Report Format --------
        if (incoming.getReportFormat() == null || incoming.getReportFormat().isEmpty()) {
            incoming.setReportFormat(existing.getReportFormat());
        }
        // -------- Report Type --------
        if (incoming.getReportType() == null || incoming.getReportType().isEmpty()) {
            incoming.setReportType(existing.getReportType());
        }
        // -------- Mail Config --------
//	    if (incoming.getMailConfig() == null) {
//	        incoming.setMailConfig(existing.getMailConfig());
//	    }
        // -------- Database Config --------
        if (incoming.getDatabaseConfig() == null) {
            incoming.setDatabaseConfig(existing.getDatabaseConfig());
        }
        // -------- File Storage Info --------
        if (incoming.getFileStorageInfo() == null || incoming.getFileStorageInfo().isEmpty()) {
            incoming.setFileStorageInfo(existing.getFileStorageInfo());
        }
        // -------- Storage Provider --------
        if (incoming.getStorageProvider() == null) {
            incoming.setStorageProvider(existing.getStorageProvider());
        }
        // -------- AES Key --------
        if (incoming.getAesKey() == null || incoming.getAesKey().isBlank()) {
            incoming.setAesKey(existing.getAesKey());
        }
        // -------- Description --------
        if (incoming.getDescription() == null || incoming.getDescription().isBlank()) {
            incoming.setDescription(existing.getDescription());
        }
        // -------- Business Time Zone --------
        if (incoming.getBusinessTimeZone() == null || incoming.getBusinessTimeZone().isBlank()) {
            incoming.setBusinessTimeZone(existing.getBusinessTimeZone());
        }
        // -------- ETL Integration --------
        if (incoming.getEtlIntegrationEnabled() == null) {
            incoming.setEtlIntegrationEnabled(existing.getEtlIntegrationEnabled());
        }
        if (incoming.getEtlTriggerMode() == null) {
            incoming.setEtlTriggerMode(existing.getEtlTriggerMode());
        }
        if (incoming.getEtlCallbackToken() == null || incoming.getEtlCallbackToken().isBlank()) {
            incoming.setEtlCallbackToken(existing.getEtlCallbackToken());
        }
    }

    private String safeDecrypt(String value, String aesKey, String fieldName) {
        if (value == null || value.isBlank()) {
            return value;
        }

        try {
            return aesUtil.decryptdataReq(value, aesKey);
        } catch (Exception ex) {
            log.warn(ReportsConstants.LOG_DECRYPT_SKIP_FIELD, fieldName);
            return value; // return original safely
        }
    }

    public boolean hasMeaningfulChanges(SystemConfiguration existing, SystemConfiguration incoming) {
        try {
            ObjectMapper mapper = new ObjectMapper();
            Map<String, Object> existingMap = mapper.convertValue(existing, new TypeReference<>() {
            });
            Map<String, Object> incomingMap = mapper.convertValue(incoming, new TypeReference<>() {
            });
            removeNonVersionedFields(existingMap);
            removeNonVersionedFields(incomingMap);
            // Detect differences
            Set<String> allKeys = new HashSet<>();
            allKeys.addAll(existingMap.keySet());
            allKeys.addAll(incomingMap.keySet());
            boolean changed = false;
            for (String key : allKeys) {
                Object oldVal = existingMap.get(key);
                Object newVal = incomingMap.get(key);
                if (!Objects.equals(oldVal, newVal)) {
                    log.info(ReportsConstants.LOG_CONFIG_CHANGE, key, safeValue(oldVal), safeValue(newVal));
                    changed = true;
                }
            }
            if (!changed) {
                log.info(ReportsConstants.LOG_CONFIG_NO_CHANGES);
            }
            return changed;
        } catch (Exception e) {
            log.info(ReportsConstants.LOG_CONFIG_COMPARE_FAILED, e);
            return true;
        }
    }

    private Object safeValue(Object value) {
        if (value == null) return null;
        String str = value.toString();
        if (str.length() > 100) {
            return str.substring(0, 100) + ReportsConstants.ELLIPSIS;
        }
        return str;
    }

    private void removeNonVersionedFields(Map<String, Object> map) {
        NON_VERSIONED_FIELDS.forEach(map::remove);
    }

    public void validateSftp(FileStorageInfo sftpInfo) {
        if (sftpInfo == null) {
            throw new IllegalArgumentException(ReportsConstants.ERR_SFTP_INFO_NULL);
        }
        if (!StringUtils.hasText(sftpInfo.getSftpHost()) || !StringUtils.hasText(sftpInfo.getSftpUser()) || !StringUtils.hasText(sftpInfo.getSftpPassword()) || sftpInfo.getSftpPort() <= 0 || !StringUtils.hasText(sftpInfo.getRemoteDir())) {
            throw new StorageValidationException(ReportsConstants.ERR_SFTP_CONFIG_INVALID);
        }
        com.jcraft.jsch.Session session = null;
        ChannelSftp sftp = null;
        try {
            JSch jsch = new JSch();
            session = jsch.getSession(sftpInfo.getSftpUser(), sftpInfo.getSftpHost(), sftpInfo.getSftpPort());
            session.setPassword(sftpInfo.getSftpPassword());
            Properties config = new Properties();
            config.put(ReportsConstants.SSH_STRICT_HOST_KEY_CHECKING, ReportsConstants.SSH_STRICT_HOST_KEY_NO);
            session.setConfig(config);
            session.connect(ReportsConstants.SFTP_CONNECTION_TIMEOUT_MS);
            sftp = (ChannelSftp) session.openChannel(ReportsConstants.SFTP_CHANNEL);
            sftp.cd(sftpInfo.getRemoteDir());
        } catch (JSchException e) {
            throw new StorageValidationException(ReportsConstants.ERR_SFTP_CONNECT_FAILED);
        } catch (SftpException e) {
            throw new StorageValidationException(ReportsConstants.ERR_SFTP_DIR_ACCESS_FAILED);
        } finally {
            if (sftp != null && sftp.isConnected()) {
                sftp.disconnect();
            }
            if (session != null && session.isConnected()) {
                session.disconnect();
            }
        }
    }

    public void validateCloud(FileStorageInfo cloudInfo) {
        if (cloudInfo == null) {
            throw new IllegalArgumentException(ReportsConstants.ERR_CLOUD_INFO_NULL);
        }
        if (cloudInfo.getCloudVendorProvider() == null) {
            throw new StorageValidationException(ReportsConstants.ERR_CLOUD_PROVIDER_REQUIRED);
        }
        switch (cloudInfo.getCloudVendorProvider()) {
            case AWS_S3:
                validateAwsS3(cloudInfo);
                break;
            default:
                throw new UnsupportedProviderException(ReportsConstants.ERR_UNSUPPORTED_CLOUD_PROVIDER + cloudInfo.getCloudVendorProvider());
        }
    }

    private void validateAwsS3(FileStorageInfo cloudInfo) {
        if (cloudInfo == null) {
            throw new IllegalArgumentException(ReportsConstants.ERR_CLOUD_INFO_NULL);
        }
        if (!StringUtils.hasText(cloudInfo.getBucketName()) || !StringUtils.hasText(cloudInfo.getRegion()) || !StringUtils.hasText(cloudInfo.getAccessKeyId()) || !StringUtils.hasText(cloudInfo.getSecretKey())) {
            throw new StorageValidationException(ReportsConstants.ERR_AWS_S3_MISSING_FIELDS);
        }
        log.info(ReportsConstants.LOG_AWS_S3_VALIDATE, cloudInfo.getBucketName(), cloudInfo.getRegion());
        try (S3Client s3 = S3Client.builder().region(Region.of(cloudInfo.getRegion())).credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(cloudInfo.getAccessKeyId(), cloudInfo.getSecretKey()))).build()) {
            s3.listObjectsV2(ListObjectsV2Request.builder().bucket(cloudInfo.getBucketName()).maxKeys(1).build());
            log.info(ReportsConstants.LOG_AWS_S3_VALIDATE_OK, cloudInfo.getBucketName());
        } catch (S3Exception e) {
            int status = e.statusCode();
            if (status == 403) {
                throw new StorageValidationException(ReportsConstants.ERR_AWS_S3_ACCESS_DENIED);
            }
            if (status == 404) {
                throw new StorageValidationException(ReportsConstants.ERR_AWS_S3_BUCKET_NOT_FOUND);
            }
            throw new StorageValidationException(ReportsConstants.ERR_AWS_S3_VALIDATION_FAILED + e.awsErrorDetails().errorMessage());
        } catch (Exception e) {
            throw new StorageValidationException(ReportsConstants.ERR_AWS_S3_VALIDATION_UNEXPECTED);
        }
    }

    public CommonResponseObject validateSmtp(MailConfig mailConfig) {
        if (mailConfig == null) {
            throw new IllegalArgumentException(ReportsConstants.ERR_SMTP_CONFIG_NULL);
        }
        if (!StringUtils.hasText(mailConfig.getHost()) || mailConfig.getPort() <= 0 || !StringUtils.hasText(mailConfig.getUsername()) || !StringUtils.hasText(mailConfig.getPassword()) || !StringUtils.hasText(mailConfig.getFromEmail())) {
            throw new MailValidationException(ReportsConstants.ERR_SMTP_CONFIG_INVALID);
        }
        Properties props = new Properties();
        props.put(ReportsConstants.SMTP_HOST, mailConfig.getHost());
        props.put(ReportsConstants.SMTP_PORT, String.valueOf(mailConfig.getPort()));
        props.put(ReportsConstants.SMTP_AUTH, String.valueOf(mailConfig.isAuth()));
        props.put(ReportsConstants.SMTP_STARTTLS_ENABLE, String.valueOf(mailConfig.isStartTls()));
        props.put(ReportsConstants.SMTP_SSL_ENABLE, String.valueOf(mailConfig.isSsl()));
        props.put(ReportsConstants.SMTP_CONNECTION_TIMEOUT, ReportsConstants.SMTP_TIMEOUT_MS);
        props.put(ReportsConstants.SMTP_TIMEOUT, ReportsConstants.SMTP_TIMEOUT_MS);
        props.put(ReportsConstants.SMTP_WRITE_TIMEOUT, ReportsConstants.SMTP_TIMEOUT_MS);
        try {
            Session session = Session.getInstance(props, new jakarta.mail.Authenticator() {
                @Override
                protected PasswordAuthentication getPasswordAuthentication() {
                    return new PasswordAuthentication(mailConfig.getUsername(), mailConfig.getPassword());
                }
            });

            Message message = new MimeMessage(session);
            message.setFrom(new InternetAddress(mailConfig.getFromEmail()));
            message.setRecipients(Message.RecipientType.TO, InternetAddress.parse(mailConfig.getUsername()));
            message.setSubject(ReportsConstants.SMTP_TEST_SUBJECT);
            message.setText(ReportsConstants.SMTP_TEST_SUCCESS_MESSAGE);
            Transport.send(message);
            Map<String, Object> responseMap = new ObjectMapper().convertValue(mailConfig, Map.class);
            responseMap.put(ReportsConstants.RESPONSE_CONNECTION_ACTIVE, true);
            return CommonResponseObject.buildResponse(true, ReportsConstants.MAIL_VALIDATION_SUCCESS, responseMap, HttpStatus.OK.value(), Instant.now());
        } catch (AuthenticationFailedException e) {
            throw new MailValidationException(ReportsConstants.ERR_SMTP_AUTH_FAILED);

        } catch (MessagingException e) {
            throw new MailValidationException(ReportsConstants.ERR_SMTP_CONNECT_FAILED);
        }
    }

    public CommonResponseObject validateMailgun(MailConfig mailConfig) {
        if (mailConfig == null) {
            return CommonResponseObject.buildResponse(false, ReportsConstants.ERR_MAILGUN_CONFIG_NULL, Map.of(ReportsConstants.RESPONSE_CONNECTION_ACTIVE, false), HttpStatus.BAD_REQUEST.value(), Instant.now());
        }
        if (!StringUtils.hasText(mailConfig.getUrl()) || !StringUtils.hasText(mailConfig.getFromEmail()) || !StringUtils.hasText(mailConfig.getPassword())) {
            return CommonResponseObject.buildResponse(false, ReportsConstants.ERR_MAILGUN_CONFIG_INVALID, Map.of(ReportsConstants.RESPONSE_CONNECTION_ACTIVE, false), HttpStatus.BAD_REQUEST.value(), Instant.now());
        }
        HttpURLConnection conn = null;
        try {
            String auth = ReportsConstants.MAILGUN_AUTH_PREFIX + mailConfig.getPassword();
            String encodedAuth = Base64.getEncoder().encodeToString(auth.getBytes(StandardCharsets.UTF_8));
            URL url = new URL(mailConfig.getUrl());
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod(ReportsConstants.HTTP_METHOD_POST);
            conn.setRequestProperty(ReportsConstants.HTTP_AUTHORIZATION, ReportsConstants.HTTP_BASIC_PREFIX + encodedAuth);
            conn.setRequestProperty(ReportsConstants.HTTP_CONTENT_TYPE, ReportsConstants.CONTENT_TYPE_FORM_URLENCODED);
            conn.setConnectTimeout(ReportsConstants.MAILGUN_TIMEOUT_MS);
            conn.setReadTimeout(ReportsConstants.MAILGUN_TIMEOUT_MS);
            conn.setDoOutput(true);
            String body = ReportsConstants.MAILGUN_PARAM_FROM + URLEncoder.encode(mailConfig.getFromEmail(), StandardCharsets.UTF_8) + ReportsConstants.MAILGUN_PARAM_TO + URLEncoder.encode(mailConfig.getFromEmail(), StandardCharsets.UTF_8) + ReportsConstants.MAILGUN_PARAM_SUBJECT + URLEncoder.encode(ReportsConstants.MAILGUN_TEST_SUBJECT, StandardCharsets.UTF_8) + ReportsConstants.MAILGUN_PARAM_TEXT + URLEncoder.encode(ReportsConstants.MAILGUN_TEST_SUCCESS_TEXT, StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.getBytes(StandardCharsets.UTF_8));
            }
            int responseCode = conn.getResponseCode();
            // Mailgun success codes
            if (responseCode != HttpURLConnection.HTTP_OK && responseCode != HttpURLConnection.HTTP_ACCEPTED) {
                return CommonResponseObject.buildResponse(false, ReportsConstants.MAILGUN_VALIDATION_FAILED_STATUS + responseCode, Map.of(ReportsConstants.RESPONSE_CONNECTION_ACTIVE, false), HttpStatus.UNPROCESSABLE_ENTITY.value(), Instant.now());
            }
            Map<String, Object> response = objectMapper.convertValue(mailConfig, Map.class);
            response.put(ReportsConstants.RESPONSE_CONNECTION_ACTIVE, true);
            return CommonResponseObject.buildResponse(true, ReportsConstants.MAILGUN_VALIDATION_SUCCESS, response, HttpStatus.OK.value(), Instant.now());
        } catch (IOException e) {
            return CommonResponseObject.buildResponse(false, ReportsConstants.ERR_MAILGUN_CONNECT_FAILED, Map.of(ReportsConstants.RESPONSE_CONNECTION_ACTIVE, false), HttpStatus.UNPROCESSABLE_ENTITY.value(), Instant.now());
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    public ExcelParseResult parseExcel(
        MultipartFile file,
        String productName,
        Integer version,
        DatabaseConfig databaseConfig,
        Object collections
    ) throws IOException {

        ExcelParseResult result = new ExcelParseResult();

        // Extract DB collections
        Set<String> dbCollections =
            extractDbCollections(collections);

        List<CustomFieldConfigData> successConfigs =
            new ArrayList<>();

        List<ExcelParseError> failures =
            new ArrayList<>();

        try (
            Workbook workbook =
                WorkbookFactory.create(
                    file.getInputStream()
                )
        ) {

            // Iterate sheets
            for (Sheet sheet : workbook) {

                String sheetName =
                    sheet.getSheetName().trim();

                String normalizedCollection =
                    sheetName.toLowerCase();

                // Collection validation
                if (!dbCollections.contains(
                    normalizedCollection
                )) {

                    failures.add(
                        new ExcelParseError(
                            sheetName,
                            null,
                            ReportsConstants
                                .ERR_COLLECTION_NOT_IN_DB
                        )
                    );

                    continue;
                }

                // DB fields
                Set<String> dbFields =
                    extractDbFields(
                        databaseConfig,
                        normalizedCollection
                    );

                if (dbFields.isEmpty()) {

                    failures.add(
                        new ExcelParseError(
                            sheetName,
                            null,
                            ReportsConstants
                                .ERR_NO_FIELDS_FOR_COLLECTION
                        )
                    );

                    continue;
                }

                List<FieldMeta> validFields =
                    new ArrayList<>();

                Iterator<Row> rows =
                    sheet.iterator();

                // skip header
                if (rows.hasNext()) {
                    rows.next();
                }

                Set<String> headerNamesSet =
                    new HashSet<>();

                while (rows.hasNext()) {

                    Row row = rows.next();

                    if (row == null) {
                        continue;
                    }

                    // SAFE FIELD READ
                    String fieldName =
                        get(row, 0);

                    // skip empty row
                    if (fieldName == null ||
                        fieldName.isBlank()) {
                        continue;
                    }

                    fieldName =
                        fieldName.trim();

                    String normalizedField =
                        fieldName.toLowerCase();

                    // Field validation
                    if (!dbFields.contains(
                        normalizedField
                    )) {

                        failures.add(
                            new ExcelParseError(
                                sheetName,
                                fieldName,
                                ReportsConstants
                                    .ERR_FIELD_NOT_IN_DB
                            )
                        );

                        continue;
                    }

                    try {

                        FieldMeta meta =
                            new FieldMeta();

                        meta.setFieldName(
                            fieldName
                        );

                        // HEADER
                        String headerName =
                            get(row, 1);

                        if (headerName == null ||
                            headerName.isBlank()) {

                            failures.add(
                                new ExcelParseError(
                                    sheetName,
                                    fieldName,
                                    "Header name is missing"
                                )
                            );

                            continue;
                        }

                        headerName =
                            headerName.trim();

                        String normalizedHeader =
                            headerName
                                .toLowerCase();

                        if (headerNamesSet.contains(
                            normalizedHeader
                        )) {

                            failures.add(
                                new ExcelParseError(
                                    sheetName,
                                    fieldName,
                                    "Duplicate header : "
                                        + headerName
                                )
                            );

                            continue;
                        }

                        meta.setHeaderName(
                            headerName
                        );

                        // DATA TYPE
                        String dataType =
                            get(row, 2);

                        if (dataType == null ||
                            dataType.isBlank()) {

                            failures.add(
                                new ExcelParseError(
                                    sheetName,
                                    fieldName,
                                    ReportsConstants
                                        .ERR_MISSING_DATA_TYPE
                                )
                            );

                            continue;
                        }

                        dataType =
                            dataType.trim();

                        meta.setDataType(
                            FieldDataType.valueOf(
                                dataType.toUpperCase()
                            )
                        );

                        meta.setSensitive(
                            Boolean.TRUE.equals(
                                parseBoolean(
                                    get(row, 3)
                                )
                            )
                        );

                        meta.setAmountGroup(
                            Boolean.TRUE.equals(
                                parseBoolean(
                                    get(row, 4)
                                )
                            )
                        );

                        meta.setDateGroup(
                            Boolean.TRUE.equals(
                                parseBoolean(
                                    get(row, 5)
                                )
                            )
                        );

                        headerNamesSet.add(
                            normalizedHeader
                        );

                        validFields.add(meta);

                    } catch (Exception ex) {

                        failures.add(
                            new ExcelParseError(
                                sheetName,
                                fieldName,
                                ReportsConstants
                                    .ERR_INVALID_FIELD_CONFIG_PREFIX
                                    + ex.getMessage()
                            )
                        );
                    }
                }

                // Success collection
                if (!validFields.isEmpty()) {

                    validFields.sort(
                        Comparator.comparing(
                            FieldMeta::getFieldName
                        )
                    );

                    CustomFieldConfigData cfg =
                        new CustomFieldConfigData();

                    cfg.setSourceCollection(
                        normalizedCollection
                    );

                    cfg.setFields(
                        validFields
                    );

                    cfg.setActive(true);

                    successConfigs.add(cfg);
                }
            }
        }

        successConfigs.sort(
            Comparator.comparing(
                CustomFieldConfigData
                    ::getSourceCollection
            )
        );

        result.setFailures(
            failures
        );

        result.setSuccessConfigs(
            successConfigs
        );

        return result;
    }
    private Set<String> extractDbCollections(Object collections) {
        if (collections instanceof Collection<?> col) {
            return col.stream().map(String::valueOf).map(String::toLowerCase).collect(Collectors.toSet());
        }
        throw new ServiceOperationException(ReportsConstants.ERR_INVALID_COLLECTIONS_OBJECT);
    }

    private Set<String> extractDbFields(DatabaseConfig databaseConfig, String collection) {
        DatabaseProvidersEnum dbType = databaseConfig.getDatabaseProvider();
        UnifiedDataSourceClient database = reportDatabaseFactory.resolve(dbType);
        CommonResponseObject response = database.fetchFieldsData(databaseConfig, OperationsEnum.FIELDS, collection);
        if (!(response.getResponseObject() instanceof MongoDataResponse mongoResponse)) {
            throw new ServiceOperationException(ReportsConstants.ERR_INVALID_FIELDS_RESPONSE);
        }
        List<String> fields = mongoResponse.getFields();
        if (fields == null || fields.isEmpty()) {
            throw new ServiceOperationException(ReportsConstants.ERR_NO_FIELDS_FOR_COLLECTION);
        }
        return fields.stream().map(String::toLowerCase).collect(Collectors.toSet());
    }

    private String normalizeExcelField(String field) {
        return field == null ? null : field.trim().replace(ReportsConstants.DOT, ReportsConstants.UNDERSCORE).toLowerCase();
    }

    private String get(Row row, int idx) {
        Cell cell = row.getCell(idx, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
        return cell == null ? null : cell.toString().trim();
    }

    private boolean parseBoolean(String value) {
        if (value == null) return false;
        value = value.trim().toLowerCase();
        return value.equals(ReportsConstants.BOOL_TRUE) || value.equals(ReportsConstants.BOOL_Y) || value.equals(ReportsConstants.BOOL_YES);
    }

    public void applyTemplateDefaults(SystemConfiguration config, SaveAction action) {
        log.info(ReportsConstants.LOG_APPLY_DEFAULTS_START, action);
        if (config == null) {
            log.error(ReportsConstants.LOG_APPLY_DEFAULTS_NULL_CONFIG);
            throw new ValidationException(ReportsConstants.ERR_SYSTEM_CONFIG_NULL);
        }
        log.info(ReportsConstants.LOG_APPLY_DEFAULTS_PROCESSING, config.getProductName());
        if (SaveAction.FINAL_SUBMIT.equals(action)) {
            log.info(ReportsConstants.LOG_APPLY_DEFAULTS_FINAL_SUBMIT);
            // Only validate if user has reached report format step
            if (config.getStepsCompleted() >= 4) {
                if (config.getReportFormat() == null || config.getReportFormat().isEmpty()) {
                    log.error(ReportsConstants.LOG_APPLY_DEFAULTS_NO_FORMATS, config.getProductName());
                    throw new ValidationException(ReportsConstants.ERR_REPORT_FORMAT_REQUIRED);
                }
            } else {
                log.info(ReportsConstants.LOG_APPLY_DEFAULTS_SKIP_VALIDATION, config.getStepsCompleted());
            }
            log.info(ReportsConstants.LOG_APPLY_DEFAULTS_VALID, config.getReportFormat());
        } else {
            log.info(ReportsConstants.LOG_APPLY_DEFAULTS_AUTO_SAVE);
        }
        if (config.getReportFormat() == null || config.getReportFormat().isEmpty()) {
            log.info(ReportsConstants.LOG_APPLY_DEFAULTS_NO_FORMATS_SKIP, config.getProductName());
            return;
        }
        for (ReportFormatEnum reportFormat : config.getReportFormat()) {
            log.info(ReportsConstants.LOG_APPLY_DEFAULTS_FORMAT, reportFormat, config.getProductName());
            if (ReportFormatEnum.PDF.equals(reportFormat)) {
                log.debug(ReportsConstants.LOG_APPLY_DEFAULTS_PDF);
                applyPdfDefaults(config);
            } else if (ReportFormatEnum.XLSX.equals(reportFormat)) {
                log.debug(ReportsConstants.LOG_APPLY_DEFAULTS_XLSX);
                applyXlsxDefaults(config);
            } else {
                log.info(ReportsConstants.LOG_APPLY_DEFAULTS_NONE, reportFormat);
            }
        }
        log.info(ReportsConstants.LOG_APPLY_DEFAULTS_DONE, config.getProductName());
    }

    private TemplateConfig applyPdfDefaults(SystemConfiguration config) {
        if (!StringUtils.hasText(config.getProductName()) || config.getReportFormat() == null) {
            throw new IllegalArgumentException(ReportsConstants.ERR_TEMPLATE_MANDATORY_FIELDS);
        }
        TemplateConfig existing = templateConfigRepository
                .findByProductNameAndReportFormatNotDeleted(config.getProductName(), ReportFormatEnum.PDF).orElse(null);
        TemplateConfig template;
        if (existing != null) {
            // OVERRIDE EXISTING
            template = existing;
            template.setUpdatedAt(Instant.now());
            template.setVersion(existing.getVersion() + 1);
        } else {
            // CREATE NEW
            template = new TemplateConfig();
            template.setProductName(config.getProductName());
            template.setReportFormat(ReportFormatEnum.PDF);
            template.setCreatedAt(Instant.now());
            template.setVersion(ReportsConstants.DEFAULT_VERSION);
        }
        FileUploadMetadata metadata = fileUploadMetadataRepository.findByProductName("DEFAULT").orElse(null);
        // APPLY PDF DEFAULTS
        // Layout
        template.setTemplateName(ReportsConstants.DEFAULT_PDF_TEMPLATE_NAME);
        template.setDescription(ReportsConstants.DEFAULT_PDF_TEMPLATE_DESC);
        // Layout
        template.setPaperSize(ReportsConstants.DEFAULT_PAPER_SIZE_A4);
        template.setOrientation(ReportsConstants.DEFAULT_ORIENTATION_PORTRAIT);
        // Fonts
        template.setFontFamily(ReportsConstants.DEFAULT_FONT_FAMILY);
        template.setTitleFontSize(10);
        template.setHeaderFontSize(8);
        template.setBodyFontSize(7);
        template.setHeaderBold(true);
        if (metadata != null) {
            template.setLogoAsset(metadata);
            template.setLogoPath(metadata.getFilePath());
        }
        // Header / Footer
        template.setHeaderText(ReportsConstants.DEFAULT_HEADER_TEXT);
        template.setShowGeneratedDate(true);
        template.setShowPageNumber(true);
        template.setFooterText(ReportsConstants.DEFAULT_FOOTER_TEXT);
        // Styling
        template.setRowStriping(true);
        template.setHeaderBgColor(ReportsConstants.DEFAULT_HEADER_BG_COLOR);
        template.setBorderColor(ReportsConstants.DEFAULT_BORDER_COLOR);
        template.setRowStripColor(ReportsConstants.DEFAULT_ROW_STRIP_COLOR);
        template.setShowSummary(true);
        template.setBorderStyle(ReportsConstants.DEFAULT_BORDER_STYLE);
        // Behavior
        template.setFreezeHeaderRow(true);
        template.setAutoFitColumns(true);
        template.setWrapText(true);
        template.setCellBorder(true);
        template.setHeaderBold(true);
        template.setIncludeTotalsRow(true);
        // Watermark
        template.setWatermarkText(ReportsConstants.DEFAULT_WATERMARK_TEXT);
        // Flags
        template.setActive(true);
        template.setDeprecated(false);
        template.setIsDeleted(false);
        // TEMPLATE CODE (generate only once)
        if (!StringUtils.hasText(template.getTemplateCode())) {
            template.setTemplateCode(TemplateConfigServiceHelperImpl.generate(template.getProductName(), template.getTemplateName()));
        }
        // SAVE
        if (existing != null) {
            return templateConfigRepository.updateWithSync(template);
        } else {
            return templateConfigRepository.create(template);
        }
    }

    private TemplateConfig applyXlsxDefaults(SystemConfiguration config) {
        if (!StringUtils.hasText(config.getProductName())) {
            throw new IllegalArgumentException(ReportsConstants.ERR_TEMPLATE_MANDATORY_FIELDS);
        }
        TemplateConfig existing = templateConfigRepository
                .findByProductNameAndReportFormatNotDeleted(config.getProductName(), ReportFormatEnum.XLSX).orElse(null);
        TemplateConfig template;
        if (existing != null) {
            // OVERRIDE EXISTING
            template = existing;
            template.setUpdatedAt(Instant.now());
            template.setVersion(existing.getVersion() + 1);
        } else {
            // CREATE NEW
            template = new TemplateConfig();
            template.setProductName(config.getProductName());
            template.setReportFormat(ReportFormatEnum.XLSX);
            template.setCreatedAt(Instant.now());
            template.setVersion(ReportsConstants.DEFAULT_VERSION);
        }
        // APPLY XLSX DEFAULTS
        template.setTemplateName(ReportsConstants.DEFAULT_XLSX_TEMPLATE_NAME);
        template.setDescription(ReportsConstants.DEFAULT_XLSX_TEMPLATE_DESC);
        template.setShowSummary(true);
        template.setXlsheaderBgColor(ReportsConstants.DEFAULT_XLSX_HEADER_BG_COLOR);
        template.setXlsHeaderFontSize(12);
        template.setXlsBodyFontSize(10);
        template.setXlsHeaderFontFamily(ReportsConstants.DEFAULT_XLSX_HEADER_FONT_FAMILY);
        template.setXlsBodyFontFamily(ReportsConstants.DEFAULT_XLSX_BODY_FONT_FAMILY);
        template.setSheetName(ReportsConstants.DEFAULT_XLSX_SHEET_NAME);
        template.setFreezeHeaderRow(true);
        template.setAutoFitColumns(true);
        template.setWrapText(true);
        template.setCellBorder(true);
        template.setHeaderBold(true);
        template.setIncludeTotalsRow(true);
        template.setActive(true);
        template.setDeprecated(false);
        template.setIsDeleted(false);
        // TEMPLATE CODE (generate only once)
        if (!StringUtils.hasText(template.getTemplateCode())) {
            template.setTemplateCode(TemplateConfigServiceHelperImpl.generate(template.getProductName(), template.getTemplateName()));
        }
        // SAVE
        if (existing != null) {
            return templateConfigRepository.updateWithSync(template);
        } else {
            return templateConfigRepository.create(template);
        }
    }

    public void syncTemplatesWithReportFormats(SystemConfiguration before, SystemConfiguration after) {
        Set<ReportFormatEnum> oldFormats = before.getReportFormat() == null ? Collections.emptySet() : new HashSet<>(before.getReportFormat());
        Set<ReportFormatEnum> newFormats = after.getReportFormat() == null ? Collections.emptySet() : new HashSet<>(after.getReportFormat());
        // REMOVED formats
        Set<ReportFormatEnum> removedFormats = new HashSet<>(oldFormats);
        removedFormats.removeAll(newFormats);
        // ADDED formats
        Set<ReportFormatEnum> addedFormats = new HashSet<>(newFormats);
        addedFormats.removeAll(oldFormats);
        // Handle removed formats → soft delete
        for (ReportFormatEnum format : removedFormats) {
            markTemplateAsDeleted(after.getProductName(), format);
        }
        // Handle added formats → create / override defaults
        for (ReportFormatEnum format : addedFormats) {
            createOrOverrideDefaultTemplate(after, format);
        }
    }

    private void markTemplateAsDeleted(String productName, ReportFormatEnum format) {
        TemplateConfig existing = templateConfigRepository
                .findByProductNameAndReportFormatNotDeleted(productName, format).orElse(null);
        if (existing != null) {
            existing.setIsDeleted(true);
            existing.setActive(false);
            existing.setUpdatedAt(Instant.now());
            templateConfigRepository.updateWithSync(existing);
        }
    }

    private void createOrOverrideDefaultTemplate(SystemConfiguration config, ReportFormatEnum format) {
        if (ReportFormatEnum.PDF.equals(format)) {
            applyPdfDefaults(config); // your existing override-enabled method
        } else if (ReportFormatEnum.XLSX.equals(format)) {
            applyXlsxDefaults(config); // your existing override-enabled method
        }
    }
}
