package com.tejas.financialplanner.security.crypto;

import com.tejas.financialplanner.exception.PiiCryptoException;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tejas.financialplanner.TestSettings;
import com.tejas.financialplanner.config.TejasProperties;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PiiCipherTest {

    private static final String NAME = "Test Customer";

    private final PiiCipher cipher = new PiiCipher(TestSettings.properties());

    @Test
    void encryptsWithTheActiveKeyAndDecryptsBack() {
        String stored = cipher.encrypt(NAME);

        assertThat(stored).startsWith("enc:v1:k2:").doesNotContain(NAME);
        assertThat(PiiCipher.isEncrypted(stored)).isTrue();
        assertThat(cipher.decrypt(stored)).isEqualTo(NAME);
    }

    @Test
    void eachEncryptionUsesAFreshIv() {
        assertThat(cipher.encrypt(NAME)).isNotEqualTo(cipher.encrypt(NAME));
    }

    @Test
    void nullAndEmptyPassThrough() {
        assertThat(cipher.encrypt(null)).isNull();
        assertThat(cipher.encrypt("")).isEmpty();
        assertThat(cipher.decrypt(null)).isNull();
        assertThat(cipher.decrypt("")).isEmpty();
    }

    @Test
    void plainTextIsReturnedUnchanged() {
        assertThat(PiiCipher.isEncrypted("someone@example.com")).isFalse();
        assertThat(cipher.decrypt("someone@example.com")).isEqualTo("someone@example.com");
    }

    @Test
    void valuesWrittenWithARotatedOutKeyStillDecrypt() {
        TejasProperties oldKeyOnly = withEncryption(new TejasProperties.Encryption("k1", TestSettings.OLD_TEST_KEY,
                List.of()));
        String storedWithOldKey = new PiiCipher(oldKeyOnly).encrypt(NAME);

        assertThat(storedWithOldKey).startsWith("enc:v1:k1:");
        assertThat(cipher.decrypt(storedWithOldKey)).isEqualTo(NAME);
    }

    @Test
    void unknownKeyIdIsRejected() {
        TejasProperties other = withEncryption(new TejasProperties.Encryption("k9", TestSettings.TEST_KEY,
                List.of()));
        String stored = new PiiCipher(other).encrypt(NAME);

        assertThatThrownBy(() -> cipher.decrypt(stored)).isInstanceOf(PiiCryptoException.class)
                .hasMessageContaining("k9").hasMessageNotContaining(NAME);
    }

    @Test
    void tamperedCiphertextIsRejected() {
        String stored = cipher.encrypt(NAME);
        String payload = stored.substring("enc:v1:k2:".length());
        byte[] bytes = Base64.getDecoder().decode(payload);
        bytes[bytes.length - 1] ^= 1;
        String tampered = "enc:v1:k2:" + Base64.getEncoder().encodeToString(bytes);

        assertThatThrownBy(() -> cipher.decrypt(tampered)).isInstanceOf(PiiCryptoException.class)
                .hasMessage("stored personal data could not be decrypted");
    }

    @ParameterizedTest
    @ValueSource(strings = {"enc:v1:", "enc:v1:k2", "enc:v1:k2:!!!notbase64", "enc:v1:k2:AAAA"})
    void malformedValuesAreRejected(String stored) {
        assertThatThrownBy(() -> cipher.decrypt(stored)).isInstanceOf(PiiCryptoException.class);
    }

    @Test
    void converterDelegatesBothWays() {
        EncryptedStringConverter converter = new EncryptedStringConverter(cipher);

        String column = converter.convertToDatabaseColumn(NAME);
        assertThat(column).startsWith("enc:v1:");
        assertThat(converter.convertToEntityAttribute(column)).isEqualTo(NAME);
    }

    private static TejasProperties withEncryption(TejasProperties.Encryption encryption) {
        TejasProperties base = TestSettings.properties();
        return new TejasProperties(base.env(), base.security(), base.rateLimit(), base.network(), base.mail(),
                base.brand(), base.s3(), encryption);
    }
}
