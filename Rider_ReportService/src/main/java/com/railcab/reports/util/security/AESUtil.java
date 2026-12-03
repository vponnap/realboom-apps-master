package com.railcab.reports.util.security;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.security.exception.CryptoOperationException;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class AESUtil {

	@Value(ReportsConstants.PROP_REPORTS_ENCRYPTION_KEY)
	public String key;

	@Value(ReportsConstants.PROP_REPORTS_AES_ENCRYPTION_KEY)
	public String AesKey;

	private static final String AES = ReportsConstants.AES;
	private static final String AES_GCM_NO_PADDING = ReportsConstants.AES_GCM_NO_PADDING;
	private static final int GCM_TAG_LENGTH = 128; // in bits
	private static final int IV_SIZE = 12; // 96 bits recommended for GCM
	private static final int SALT_SIZE = 16; // for PBKDF2
	private static final int ITERATION_COUNT = 65536;
	private static final int KEY_SIZE = 128;

	/**
	 * Base64 AES key of the original service's "hard-coded key" operations (encryptdata/decryptdata). It used to be a
	 * constant in source code; it is now supplied by configuration ({@code reports.legacy-aes-key-base64}) with the same
	 * value, so data encrypted by the original service still decrypts. Rotate it: see docs/SECRETS_TO_ROTATE.md.
	 */
	@Value("${reports.legacy-aes-key-base64}")
	private String legacyAesKeyBase64;
	private static final String AES_ALGO = ReportsConstants.AES_GCM_NO_PADDING;
	private static final int IV_LENGTH = 12; // bytes

	private static final ObjectMapper objectMapper = new ObjectMapper();

	public String encryTokenPanNo(String number) {
		try {
			if (number != null) {
				return encrypt(number, AesKey);
			}
		} catch (Exception e) {
			log.error(ReportsConstants.LOG_AES_ENCRYPT_TOKEN_FAILED, e);
		}
		return null;

	}

	// ThreadLocal Cipher for AES/GCM encryption (hardcoded key)
	// Used by encryptdata() and decryptdata() methods
	private static final ThreadLocal<Cipher> CIPHER_HARDCODED = ThreadLocal.withInitial(() -> {
		try {
			return Cipher.getInstance(AES_ALGO);
		} catch (GeneralSecurityException e) {
			throw new CryptoOperationException(ReportsConstants.ERR_AES_GCM_INIT_FAILED, e);
		}
	});

	public String decryTokenPanNo(String number) {
		try {
			if (number != null) {
				return decrypt(number, AesKey);
			}
		} catch (Exception e) {
			log.error(ReportsConstants.LOG_AES_DECRYPT_TOKEN_FAILED, e);
		}
		return null;

	}

	private SecretKeySpec deriveKey(String secret, byte[] salt) throws Exception {
		PBEKeySpec spec = new PBEKeySpec(secret.toCharArray(), salt, ITERATION_COUNT, KEY_SIZE);
		SecretKeyFactory factory = SecretKeyFactory.getInstance(ReportsConstants.PBKDF2_WITH_HMAC_SHA256);
		byte[] keyBytes = factory.generateSecret(spec).getEncoded();
		return new SecretKeySpec(keyBytes, AES);
	}

	public <T> String encrypt(T objectToEncrypt, String secret) throws Exception {
		byte[] iv = new byte[IV_SIZE];
		byte[] salt = new byte[SALT_SIZE];
		SecureRandom random = new SecureRandom();
		random.nextBytes(iv);
		random.nextBytes(salt);

		SecretKeySpec keySpec = deriveKey(secret, salt);
		Cipher cipher = Cipher.getInstance(AES_GCM_NO_PADDING);
		GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);
		cipher.init(Cipher.ENCRYPT_MODE, keySpec, spec);

		String plainText = objectToEncrypt instanceof String ? (String) objectToEncrypt
				: objectMapper.writeValueAsString(objectToEncrypt);

		byte[] encrypted = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));

		ByteBuffer buffer = ByteBuffer.allocate(salt.length + iv.length + encrypted.length);
		buffer.put(salt);
		buffer.put(iv);
		buffer.put(encrypted);

		return Base64.getEncoder().encodeToString(buffer.array());
	}

	public <T> String decryptData(String base64Data, String secret) throws Exception {
		byte[] decoded = Base64.getDecoder().decode(base64Data);

		ByteBuffer buffer = ByteBuffer.wrap(decoded);

		byte[] salt = new byte[SALT_SIZE];
		byte[] iv = new byte[IV_SIZE];
		buffer.get(salt);
		buffer.get(iv);

		byte[] encryptedData = new byte[buffer.remaining()];
		buffer.get(encryptedData);

		SecretKeySpec keySpec = deriveKey(secret, salt);
		Cipher cipher = Cipher.getInstance(AES_GCM_NO_PADDING);
		GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);
		cipher.init(Cipher.DECRYPT_MODE, keySpec, spec);

		byte[] decrypted = cipher.doFinal(encryptedData);
		String decryptedText = new String(decrypted, StandardCharsets.UTF_8);

		return decryptedText;
	}

	private SecretKey getKey() {
		byte[] decodedKey = Base64.getDecoder().decode(legacyAesKeyBase64);
		return new SecretKeySpec(decodedKey, ReportsConstants.AES);
	}

	private static SecretKey getKeyFromBase64(String base64Key) {
		byte[] keyBytes = Base64.getDecoder().decode(base64Key);
		return new SecretKeySpec(keyBytes, ReportsConstants.AES);
	}

	public static String encrypt(String plainText, String base64AesKey) {

		if (!StringUtils.hasText(plainText)) {
			throw new IllegalArgumentException(ReportsConstants.ERR_PLAINTEXT_EMPTY);
		}

		if (!StringUtils.hasText(base64AesKey)) {
			throw new IllegalArgumentException(ReportsConstants.ERR_AES_KEY_EMPTY);
		}

		try {
			byte[] iv = new byte[IV_LENGTH];
			SecureRandom.getInstanceStrong().nextBytes(iv);

			Cipher cipher = Cipher.getInstance(AES_ALGO);
			cipher.init(Cipher.ENCRYPT_MODE, getKeyFromBase64(base64AesKey), new GCMParameterSpec(GCM_TAG_LENGTH, iv));

			byte[] cipherBytes = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));

			byte[] combined = new byte[iv.length + cipherBytes.length];
			System.arraycopy(iv, 0, combined, 0, iv.length);
			System.arraycopy(cipherBytes, 0, combined, iv.length, cipherBytes.length);

			return Base64.getEncoder().encodeToString(combined);

		} catch (Exception e) {
			throw new CryptoOperationException(ReportsConstants.ERR_ENCRYPTION_FAILED, e);
		}
	}

	public static String decrypt(String encryptedBase64, String base64AesKey) {

		if (!StringUtils.hasText(encryptedBase64)) {
			throw new IllegalArgumentException(ReportsConstants.ERR_ENCRYPTED_BASE64_EMPTY);
		}

		if (!StringUtils.hasText(base64AesKey)) {
			throw new IllegalArgumentException(ReportsConstants.ERR_AES_KEY_EMPTY);
		}

		try {
			byte[] decoded = Base64.getDecoder().decode(encryptedBase64);

			if (decoded.length <= IV_LENGTH) {
				throw new CryptoOperationException(ReportsConstants.ERR_INVALID_ENCRYPTED_PAYLOAD_FORMAT, null);
			}

			byte[] iv = Arrays.copyOfRange(decoded, 0, IV_LENGTH);
			byte[] cipherBytes = Arrays.copyOfRange(decoded, IV_LENGTH, decoded.length);

			Cipher cipher = Cipher.getInstance(AES_ALGO);
			cipher.init(Cipher.DECRYPT_MODE, getKeyFromBase64(base64AesKey), new GCMParameterSpec(GCM_TAG_LENGTH, iv));

			byte[] plainBytes = cipher.doFinal(cipherBytes);
			return new String(plainBytes, StandardCharsets.UTF_8);

		} catch (IllegalArgumentException e) {
			// Base64 decode failure
			throw new CryptoOperationException(ReportsConstants.ERR_INVALID_ENCRYPTED_PAYLOAD, e);

		} catch (AEADBadTagException e) {
			// Wrong key or tampered data
			throw new CryptoOperationException(ReportsConstants.ERR_DECRYPTION_INVALID_KEY, e);

		} catch (Exception e) {
			throw new CryptoOperationException(ReportsConstants.ERR_DECRYPTION_FAILED, e);
		}
	}

	public String encryptdata(String data) {
		if (data == null) {
			throw new IllegalArgumentException(ReportsConstants.ERR_DATA_NULL);
		}
		try {
			byte[] iv = new byte[IV_LENGTH];
			new SecureRandom().nextBytes(iv);

			Cipher cipher = Cipher.getInstance(AES_ALGO);
			GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);
			cipher.init(Cipher.ENCRYPT_MODE, getKey(), spec);

			byte[] encrypted = cipher.doFinal(data.getBytes(StandardCharsets.UTF_8));

			byte[] combined = new byte[iv.length + encrypted.length];
			System.arraycopy(iv, 0, combined, 0, iv.length);
			System.arraycopy(encrypted, 0, combined, iv.length, encrypted.length);

			return Base64.getEncoder().encodeToString(combined);
		} catch (Exception e) {
			throw new CryptoOperationException(ReportsConstants.ERR_ENCRYPTION_FAILED, e);
		}
	}

	public String decryptdata(String encryptedData) {
		if (!StringUtils.hasText(encryptedData)) {
			throw new IllegalArgumentException(ReportsConstants.ERR_ENCRYPTED_DATA_EMPTY);
		}
		try {
			byte[] decoded = Base64.getDecoder().decode(encryptedData);

			// Extract IV and ciphertext
			byte[] iv = Arrays.copyOfRange(decoded, 0, IV_LENGTH);
			byte[] encrypted = Arrays.copyOfRange(decoded, IV_LENGTH, decoded.length);

			Cipher cipher = Cipher.getInstance(AES_ALGO);
			GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);
			cipher.init(Cipher.DECRYPT_MODE, getKey(), spec);

			byte[] decrypted = cipher.doFinal(encrypted);
			return new String(decrypted, StandardCharsets.UTF_8);
		} catch (IllegalArgumentException e) {
			// Base64 decode failure
			throw new CryptoOperationException(ReportsConstants.ERR_INVALID_ENCRYPTED_PAYLOAD, e);

		} catch (AEADBadTagException e) {
			// Wrong key or tampered data
			throw new CryptoOperationException(ReportsConstants.ERR_DECRYPTION_INVALID_KEY, e);

		} catch (Exception e) {
			throw new CryptoOperationException(ReportsConstants.ERR_DECRYPTION_FAILED, e);
		}
	}

	// Encrypt multiple fields at once (returns Map)
	public Map<String, String> encryptFields(Map<String, String> fields) {
		Map<String, String> encryptedMap = new HashMap<>();
		fields.forEach((key, value) -> encryptedMap.put(key, encryptdata(value)));
		return encryptedMap;
	}

	// Decrypt multiple fields at once (returns Map)
	public Map<String, String> decryptFields(Map<String, String> fields) {
		Map<String, String> decryptedMap = new HashMap<>();
		fields.forEach((key, value) -> decryptedMap.put(key, decryptdata(value)));
		return decryptedMap;
	}

	public Map<String, String> decryptFieldsReq(Map<String, String> fields, String val) {
		Map<String, String> decryptedMap = new HashMap<>(fields.size());

		fields.forEach((key, value) -> {
			if (value != null && !value.isEmpty()) {
				decryptedMap.put(key, decryptdataReq(value, val));
			} else {
				decryptedMap.put(key, value); // preserve null/empty
			}
		});

		return decryptedMap;
	}

	// for Dynamic Aes Keys We are using the following Methods
	public String decryptdataReq(String encryptedData, String val) {
		try {
			byte[] decoded = Base64.getDecoder().decode(encryptedData);

			// Extract IV and ciphertext
			byte[] iv = Arrays.copyOfRange(decoded, 0, IV_LENGTH);
			byte[] encrypted = Arrays.copyOfRange(decoded, IV_LENGTH, decoded.length);

			// Use ThreadLocal Cipher (performance optimization: 5-15ms → 0.5ms)
			Cipher cipher = CIPHER_HARDCODED.get();
			GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);
			cipher.init(Cipher.DECRYPT_MODE, getKeyReq(val), spec);

			byte[] decrypted = cipher.doFinal(encrypted);
			return new String(decrypted, StandardCharsets.UTF_8);
		} catch (IllegalArgumentException e) {
			// Base64 decode error
			throw new CryptoOperationException(ReportsConstants.ERR_INVALID_ENCRYPTED_PAYLOAD, e);
		} catch (AEADBadTagException e) {
			// Data tampered / wrong key
			throw new CryptoOperationException(ReportsConstants.ERR_DECRYPTION_INVALID_KEY, e);
		} catch (Exception e) {
			throw new CryptoOperationException(ReportsConstants.ERR_DECRYPTION_OPERATION_FAILED, e);
		}
	}

	public String encryptdataReq(String data, String val) {
		try {
			if (data != null) {
				byte[] iv = new byte[IV_LENGTH];
				new SecureRandom().nextBytes(iv);

				Cipher cipher = Cipher.getInstance(AES_ALGO);
				GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);
				cipher.init(Cipher.ENCRYPT_MODE, getKeyReq(val), spec);

				byte[] encrypted = cipher.doFinal(data.getBytes(StandardCharsets.UTF_8));

				byte[] combined = new byte[iv.length + encrypted.length];
				System.arraycopy(iv, 0, combined, 0, iv.length);
				System.arraycopy(encrypted, 0, combined, iv.length, encrypted.length);

				return Base64.getEncoder().encodeToString(combined);
			}
		} catch (Exception e) {
			throw new CryptoOperationException(ReportsConstants.ERR_ENCRYPTION_OPERATION_FAILED, e);
		}
		return null;
	}

	private static SecretKey getKeyReq(String val) {
		byte[] decodedKey = Base64.getDecoder().decode(val);
		return new SecretKeySpec(decodedKey, ReportsConstants.AES);
	}

}
