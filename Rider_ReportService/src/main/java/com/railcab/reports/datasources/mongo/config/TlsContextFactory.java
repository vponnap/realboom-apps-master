package com.railcab.reports.datasources.mongo.config;

import com.railcab.reports.constants.ReportsConstants;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;

import javax.net.ssl.KeyManager;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;

/**
 * Utility class for creating SSL/TLS contexts for secure connections.
 *
 * <p>
 * This factory supports:
 * <ul>
 * <li>Loading a client certificate from a PKCS#12 keystore.</li>
 * <li>Loading CA certificates from PEM-encoded bytes.</li>
 * <li>Creating a default trust manager if no CA certificate is provided.</li>
 * </ul>
 * </p>
 *
 * <p>
 * The resulting {@link SSLContext} can be used for SSL/TLS connections, for
 * example when configuring MongoDB clients or HTTP clients with custom
 * certificates.
 * </p>
 *
 * <p>
 * Usage example:
 * 
 * <pre>{@code
 * SSLContext sslContext = TlsContextFactory.build(clientPkcs12Bytes, clientPassword, caPemBytes);
 * }</pre>
 * </p>
 */
public final class TlsContextFactory {

	private TlsContextFactory() {
		// Utility class; prevent instantiation
	}

	/**
	 * Build an {@link SSLContext} using optional client and CA certificates.
	 *
	 * @param clientPkcs12   the PKCS#12 client keystore bytes (may be null for no
	 *                       client certificate)
	 * @param clientPassword the password for the client keystore (may be null if no
	 *                       client certificate)
	 * @param caPem          the PEM-encoded CA certificate bytes (may be null to
	 *                       use default JVM trust)
	 * @return an initialized {@link SSLContext}
	 * @throws Exception if there is an error loading certificates or initializing
	 *                   the context
	 */
	public static SSLContext build(byte[] clientPkcs12, char[] clientPassword, byte[] caPem) throws Exception {
		// Initialize KeyManagers from client PKCS#12, if provided
		KeyManager[] keyManagers = null;
		if (clientPkcs12 != null && clientPkcs12.length > 0) {
			KeyStore ks = KeyStore.getInstance(ReportsConstants.KEYSTORE_TYPE_PKCS12);
			ks.load(new ByteArrayInputStream(clientPkcs12), clientPassword);
			KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
			kmf.init(ks, clientPassword);
			keyManagers = kmf.getKeyManagers();
		}

		// Initialize TrustManagers from CA PEM, or use default if null
		TrustManager[] trustManagers;
		if (caPem != null && caPem.length > 0) {
			KeyStore ts = KeyStore.getInstance(KeyStore.getDefaultType());
			ts.load(null); // create empty keystore

			String pem = new String(caPem, StandardCharsets.US_ASCII);
			String[] blocks = pem.split("-----END CERTIFICATE-----");
			int i = 0;
			for (String block : blocks) {
				if (!block.contains("-----BEGIN CERTIFICATE-----"))
					continue;
				String certPem = block.substring(block.indexOf("-----BEGIN CERTIFICATE-----"))
						+ "-----END CERTIFICATE-----\n";
				CertificateFactory cf = CertificateFactory.getInstance("X.509");
				X509Certificate cert = (X509Certificate) cf
						.generateCertificate(new ByteArrayInputStream(certPem.getBytes(StandardCharsets.US_ASCII)));
				ts.setCertificateEntry("ca-" + (i++), cert);
			}

			TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
			tmf.init(ts);
			trustManagers = tmf.getTrustManagers();
		} else {
			TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
			tmf.init((KeyStore) null); // use default JVM trust
			trustManagers = tmf.getTrustManagers();
		}

		// Initialize and return SSLContext
		SSLContext ctx = SSLContext.getInstance("TLS");
		ctx.init(keyManagers, trustManagers, new SecureRandom());
		return ctx;
	}
}
