package com.solo.framework.common.util;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * AES-GCM加解密工具类。
 */
public final class AesGcmUtils {

    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int NONCE_LENGTH = 12;
    private static final int TAG_LENGTH_BITS = 128;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    /**
     * 工具类仅提供静态方法，限制外部实例化。
     */
    private AesGcmUtils() {}

    /**
     * 使用Base64编码的AES密钥加密文本。 <p>返回值格式为Base64(nonce + cipherText + authenticationTag)，每次加密都会生成新的随机nonce。
     *
     * @param plainText 待加密文本
     * @param base64Key Base64编码的16、24或32字节AES密钥
     * @return Base64编码的AES-GCM密文
     */
    public static String encrypt(String plainText, String base64Key) {
        // 每次加密使用新随机 nonce，并按约定拼接认证密文。
        try {
            // 每次加密生成独立 nonce，避免同一密钥下重复使用认证输入。
            byte[] nonce = new byte[NONCE_LENGTH];
            SECURE_RANDOM.nextBytes(nonce);


            // 初始化认证加密器并处理 UTF-8 正文。
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(
                    Cipher.ENCRYPT_MODE,
                    buildSecretKey(base64Key),
                    new GCMParameterSpec(TAG_LENGTH_BITS, nonce));
            byte[] cipherText = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));


            // 按约定将 nonce、密文和认证标签合并编码。
            return Base64.getEncoder()
                    .encodeToString(
                            ByteBuffer.allocate(nonce.length + cipherText.length)
                                    .put(nonce)
                                    .put(cipherText)
                                    .array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("AES-GCM加密失败", e);
        }
    }

    /**
     * 使用Base64编码的AES密钥解密文本。
     *
     * @param encryptedText Base64编码的AES-GCM密文
     * @param base64Key Base64编码的16、24或32字节AES密钥
     * @return 解密后的原始文本
     */
    public static String decrypt(String encryptedText, String base64Key) {
        // 拆分 nonce 与认证密文，认证成功后才返回正文。
        try {
            // 先解码传输格式，再检查 nonce 边界。
            byte[] encryptedBytes = Base64.getDecoder().decode(encryptedText);
            if (encryptedBytes.length <= NONCE_LENGTH) {
                throw new IllegalArgumentException("AES-GCM密文格式不正确");
            }


            // 拆分 nonce 与认证密文，认证标签由 GCM 在解密时核对。
            byte[] nonce = new byte[NONCE_LENGTH];
            byte[] cipherText = new byte[encryptedBytes.length - NONCE_LENGTH];
            System.arraycopy(encryptedBytes, 0, nonce, 0, nonce.length);
            System.arraycopy(encryptedBytes, nonce.length, cipherText, 0, cipherText.length);


            // 认证通过后才将解密结果作为 UTF-8 正文返回。
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(
                    Cipher.DECRYPT_MODE,
                    buildSecretKey(base64Key),
                    new GCMParameterSpec(TAG_LENGTH_BITS, nonce));
            return new String(cipher.doFinal(cipherText), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("AES-GCM解密失败", e);
        }
    }

    /**
     * 解析并校验AES密钥。
     *
     * @param base64Key Base64编码的AES密钥
     * @return AES密钥对象
     */
    private static SecretKeySpec buildSecretKey(String base64Key) {
        // 解析 Base64 编码的密钥，再校验 AES 支持的字节长度。
        byte[] keyBytes;

        try {
            keyBytes = Base64.getDecoder().decode(base64Key);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("AES密钥必须使用Base64编码", e);
        }

        if (keyBytes.length != 16 && keyBytes.length != 24 && keyBytes.length != 32) {
            throw new IllegalArgumentException("AES密钥解码后长度必须为16、24或32字节");
        }

        return new SecretKeySpec(keyBytes, "AES");
    }

}
