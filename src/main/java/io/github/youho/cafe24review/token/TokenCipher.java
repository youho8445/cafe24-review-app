package io.github.youho.cafe24review.token;

import io.github.youho.cafe24review.config.TokenProperties;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * 토큰 암호화(AES-256-GCM).
 *
 * <p>DB가 유출돼도 토큰을 쓸 수 없게 한다. AAD에 "mall_id:필드명"을 넣어, 암호문을 다른 몰이나 다른 칼럼으로 옮겨 붙이면 복호화가 실패하게 한다. 저장
 * 형식: Base64(IV 12바이트 || 암호문+태그).
 */
@Component
public class TokenCipher {

  private static final int IV_LENGTH = 12;
  private static final int TAG_BITS = 128;

  private final SecretKey key;
  private final SecureRandom random = new SecureRandom();

  public TokenCipher(TokenProperties props) {
    if (props.encryptionKey() == null || props.encryptionKey().isBlank()) {
      throw new IllegalStateException("app.token.encryption-key (TOKEN_ENCRYPTION_KEY) is not set");
    }
    byte[] raw = Base64.getDecoder().decode(props.encryptionKey());
    if (raw.length != 32) {
      throw new IllegalStateException("TOKEN_ENCRYPTION_KEY must be 32 bytes (Base64)");
    }
    this.key = new SecretKeySpec(raw, "AES");
  }

  public String encrypt(String plaintext, String mallId, String field) {
    try {
      byte[] iv = new byte[IV_LENGTH];
      random.nextBytes(iv);
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
      cipher.updateAAD(aad(mallId, field));
      byte[] ct = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
      return Base64.getEncoder()
          .encodeToString(ByteBuffer.allocate(iv.length + ct.length).put(iv).put(ct).array());
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("token encryption failed", e);
    }
  }

  public String decrypt(String encoded, String mallId, String field) {
    try {
      byte[] all = Base64.getDecoder().decode(encoded);
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, all, 0, IV_LENGTH));
      cipher.updateAAD(aad(mallId, field));
      byte[] pt = cipher.doFinal(all, IV_LENGTH, all.length - IV_LENGTH);
      return new String(pt, StandardCharsets.UTF_8);
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("token decryption failed", e);
    }
  }

  private static byte[] aad(String mallId, String field) {
    return (mallId + ":" + field).getBytes(StandardCharsets.UTF_8);
  }
}
