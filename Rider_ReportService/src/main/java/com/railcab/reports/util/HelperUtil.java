package com.railcab.reports.util;

import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

import org.springframework.stereotype.Component;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.security.dto.AESPublicKeyVO;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.exceptions.ExternalSystemException;
import com.railcab.reports.exceptions.ServiceOperationException;
import com.railcab.reports.setup.systemconfig.model.TempStorage;
import com.railcab.reports.setup.systemconfig.repository.TempStorageRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class HelperUtil {

	private final TempStorageRepository tempStorageRepository;

	public static String generateBase64AES256Key() throws Exception {
		KeyGenerator keyGen = KeyGenerator.getInstance(ReportsConstants.AES);
		keyGen.init(ReportsConstants.AES_KEY_SIZE_256); // 256-bit key size
		SecretKey secretKey = keyGen.generateKey();
		byte[] rawKey = secretKey.getEncoded();
		return Base64.getEncoder().encodeToString(rawKey);
	}

	private AESPublicKeyVO buildAesKeyResponse(String id, String aesKey) {
		AESPublicKeyVO response = new AESPublicKeyVO();
		response.setKey_index(id);
		response.setAesKey(aesKey);
		return response;
	}

	public AESPublicKeyVO getAesKey(boolean createTSQ) {
		try {
			String aesKey = generateBase64AES256Key();
			if (aesKey == null || aesKey.isBlank()) {
				throw new IllegalStateException(ReportsConstants.ERR_AES_KEY_GENERATED_EMPTY);
			}
			Map<String, Object> persist = new HashMap<>();
			persist.put(ReportsConstants.KEY_AES, aesKey);
			TempStorage ts = new TempStorage();
			ts.setKvObj(persist);
			TempStorage saved = tempStorageRepository.save(ts);
			if (saved == null || saved.getId() == null) {
				throw new ExternalSystemException(ReportsConstants.ERR_AES_PERSIST_FAILED);
			}
			return buildAesKeyResponse(saved.getId(), aesKey);
		} catch (ExternalSystemException ex) {
			// infra failure (Mongo, DB, etc.)
			log.error(ReportsConstants.LOG_AES_PERSIST_FAILED, ex);
			throw ex;
		} catch (Exception ex) {
			// unexpected failure
			log.error(ReportsConstants.LOG_AES_KEY_GENERATION_FAILED, ex);
			throw new ServiceOperationException(ReportsConstants.ERR_AES_PRETOKEN_GENERATION_FAILED, ex);
		}
	}

	public void validateRequest(CommonRequestObject reqObj, String errorMsg) {
		if (reqObj == null || reqObj.getRequestObject() == null) {
			throw new IllegalArgumentException(errorMsg);
		}
	}

}
