package com.railcab.reports.util.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

public final class HashUtil {

	private HashUtil() {
	}
	public static String sha256(String input) {
		try {
			MessageDigest md = MessageDigest.getInstance("SHA-256");
			byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
			// Shorten for readability (still safe for keys)
			return Base64.getUrlEncoder().withoutPadding().encodeToString(digest).substring(0, 16);

		} catch (Exception e) {
			throw new IllegalStateException("Failed to hash input", e);
		}
	}
}
