package com.solo.framework.common.util;

import static org.junit.Assert.*;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.junit.Test;

/**
 * 验证 AES-GCM 的格式兼容和完整性校验。
 */
public class AesGcmUtilsTest {

    /**
     * 支持的三种密钥长度均可往返，非法编码及过短密文明确失败。
     */
    @Test
    public void validatesAllKeyAndPayloadBoundaries() {
        for (int length : new int[] {16, 24, 32}) {
            String key = Base64.getEncoder().encodeToString(new byte[length]);
            assertEquals("value", AesGcmUtils.decrypt(AesGcmUtils.encrypt("value", key), key));
        }
        assertThrows(IllegalArgumentException.class, () -> AesGcmUtils.encrypt("value", "*"));
        String key = Base64.getEncoder().encodeToString(new byte[16]);
        assertThrows(IllegalStateException.class, () -> AesGcmUtils.decrypt("*", key));
        assertThrows(
                IllegalStateException.class,
                () -> AesGcmUtils.decrypt(Base64.getEncoder().encodeToString(new byte[12]), key));
    }

    /**
     * 空文本与多字节文本可以解密，重复加密使用不同随机数。
     */
    @Test
    public void roundTripsAndUsesRandomNonce() {
        // 准备测试数据和依赖。
        byte[] key = new byte[16];

        // 执行当前场景。
        new SecureRandom().nextBytes(key);

        // 准备测试数据和依赖。
        String encodedKey = Base64.getEncoder().encodeToString(key);
        String first = AesGcmUtils.encrypt("测试", encodedKey);
        String second = AesGcmUtils.encrypt("测试", encodedKey);

        // 验证返回值、状态及依赖调用。
        assertNotEquals(first, second);
        assertEquals("测试", AesGcmUtils.decrypt(first, encodedKey));
        assertEquals("", AesGcmUtils.decrypt(AesGcmUtils.encrypt("", encodedKey), encodedKey));
    }

    /**
     * 外部按约定格式加密的数据可读取，篡改密文会导致认证失败。
     *
     * @throws Exception 当前操作无法完成时抛出
     */
    @Test
    public void readsCompatibleFormatAndRejectsTampering() throws Exception {
        // 准备测试数据和依赖。
        byte[] key = new byte[16];
        byte[] nonce = new byte[12];

        // 执行当前场景。
        new SecureRandom().nextBytes(key);
        new SecureRandom().nextBytes(nonce);

        // 准备测试数据和依赖。
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");

        // 执行当前场景。
        cipher.init(
                Cipher.ENCRYPT_MODE,
                new SecretKeySpec(key, "AES"),
                new GCMParameterSpec(128, nonce));

        // 准备测试数据和依赖。
        byte[] encrypted = cipher.doFinal("data".getBytes(StandardCharsets.UTF_8));
        byte[] payload = Arrays.copyOf(nonce, nonce.length + encrypted.length);

        // 执行当前场景。
        System.arraycopy(encrypted, 0, payload, nonce.length, encrypted.length);

        // 准备测试数据和依赖。
        String encodedKey = Base64.getEncoder().encodeToString(key);

        // 验证返回值、状态及依赖调用。
        assertEquals(
                "data",
                AesGcmUtils.decrypt(Base64.getEncoder().encodeToString(payload), encodedKey));

        // 执行当前场景。
        payload[payload.length - 1] ^= 1;

        // 执行当前场景，并在结束后清理测试资源。
        try {
            AesGcmUtils.decrypt(Base64.getEncoder().encodeToString(payload), encodedKey);
            fail("篡改内容应认证失败");
        } catch (IllegalStateException expected) {
            assertNotNull(expected.getCause());
        }

        try {
            AesGcmUtils.encrypt("data", Base64.getEncoder().encodeToString(new byte[3]));
            fail("密钥长度错误应被拒绝");
        } catch (IllegalArgumentException expected) {
            assertNotNull(expected.getMessage());
        }
    }

}
