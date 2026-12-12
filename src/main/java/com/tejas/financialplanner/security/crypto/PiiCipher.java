package com.tejas.financialplanner.security.crypto;

import com.tejas.financialplanner.exception.PiiCryptoException;
import com.tejas.financialplanner.config.TejasProperties;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Encrypts personal data before it is written to the database, using the
 * JDK's AES-256-GCM (no custom cryptography). Stored form:
 * {@code enc:v1:<keyId>:<base64(iv || ciphertext+tag)>}.
 *
 * <p>Values without the {@code enc:v1:} prefix are plain text; they are
 * returned unchanged and encrypted the next time the row is saved.
 */
@Component
public class PiiCipher {

    static final String PREFIX = "enc:v1:";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final byte[] AAD = "tejas-pii-v1".getBytes(StandardCharsets.US_ASCII);

    private final String activeKeyId;
    private final Map<String, SecretKey> keys;
    private final SecureRandom random = new SecureRandom();

    public PiiCipher(TejasProperties properties) {
        TejasProperties.Encryption config = properties.encryption();
        Map<String, SecretKey> loaded = new HashMap<>();
        for (String entry : config.previousKeys()) {
            int colon = entry.indexOf(':');
            loaded.put(entry.substring(0, colon), key(entry.substring(colon + 1)));
        }
        loaded.put(config.activeKeyId(), key(config.activeKey()));
        this.activeKeyId = config.activeKeyId();
        this.keys = Map.copyOf(loaded);
    }

    private static SecretKey key(String base64) {
        return new SecretKeySpec(Base64.getDecoder().decode(base64.trim()), "AES");
    }

    /** Encrypts with the active key. Null stays null and empty stays empty. */
    public String encrypt(String plaintext) {
        if (plaintext == null || plaintext.isEmpty()) {
            return plaintext;
        }
        byte[] iv = new byte[IV_BYTES];
        random.nextBytes(iv);
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, keys.get(activeKeyId), new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(AAD);
            byte[] sealed = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] out = new byte[IV_BYTES + sealed.length];
            System.arraycopy(iv, 0, out, 0, IV_BYTES);
            System.arraycopy(sealed, 0, out, IV_BYTES, sealed.length);
            return PREFIX + activeKeyId + ":" + Base64.getEncoder().encodeToString(out);
        } catch (GeneralSecurityException e) {
            throw new PiiCryptoException("personal data could not be encrypted", e);
        }
    }

    /** Decrypts a stored value; plain text written before encryption is returned as is. */
    public String decrypt(String stored) {
        if (stored == null || !stored.startsWith(PREFIX)) {
            return stored;
        }
        String rest = stored.substring(PREFIX.length());
        int colon = rest.indexOf(':');
        if (colon <= 0) {
            throw new PiiCryptoException("stored personal data has an invalid format", null);
        }
        SecretKey key = keys.get(rest.substring(0, colon));
        if (key == null) {
            // The key id is not secret; it tells operators which key to restore.
            throw new PiiCryptoException("no decryption key configured for key id " + rest.substring(0, colon), null);
        }
        try {
            byte[] in = Base64.getDecoder().decode(rest.substring(colon + 1));
            if (in.length <= IV_BYTES) {
                throw new PiiCryptoException("stored personal data has an invalid format", null);
            }
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, in, 0, IV_BYTES));
            cipher.updateAAD(AAD);
            byte[] plain = cipher.doFinal(in, IV_BYTES, in.length - IV_BYTES);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException | GeneralSecurityException e) {
            throw new PiiCryptoException("stored personal data could not be decrypted", e);
        }
    }

    /** True when the value was encrypted by this class (used by tests and backfills). */
    public static boolean isEncrypted(String stored) {
        return stored != null && stored.startsWith(PREFIX);
    }
}
