package com.solo.framework.common.util;

import static org.junit.Assert.*;

import java.security.*;
import java.security.spec.AlgorithmParameterSpec;
import java.util.Base64;
import javax.crypto.*;
import org.junit.Test;

/**
 * 验证底层加密提供器失效时的公开异常边界。
 */
public class EncryptionFailureTest {

    /**
     * 加密执行失败时保留原因并给出固定异常提示。
     */
    @Test
    public void wrapsProviderFailure() {
        Provider provider = new Provider("SoloFailureTest", 1.0, "仅供测试的故障提供器") {

        };

        provider.put("Cipher.AES/GCM/NoPadding", FailingCipher.class.getName());
        Security.insertProviderAt(provider, 1);
        try {
            String key = Base64.getEncoder().encodeToString(new byte[16]);
            IllegalStateException failure =
                    assertThrows(
                            IllegalStateException.class, () -> AesGcmUtils.encrypt("value", key));
            assertEquals("AES-GCM加密失败", failure.getMessage());
            assertTrue(failure.getCause() instanceof BadPaddingException);
        } finally {
            Security.removeProvider(provider.getName());
        }
    }

    /**
     * 在实际加密阶段失败的加密提供器。
     */
    public static class FailingCipher extends CipherSpi {

        /**
         * 接受算法模式，由初始化阶段统一报告故障。
         *
         * @param mode 请求模式
         */
        protected void engineSetMode(String mode) {}

        /**
         * 接受填充配置，由初始化阶段统一报告故障。
         *
         * @param padding 填充方式
         */
        protected void engineSetPadding(String padding) {}

        /**
         * 返回测试块大小。
         *
         * @return 零
         */
        protected int engineGetBlockSize() {
            return 0;
        }

        /**
         * 返回输入长度，不参与实际加密。
         *
         * @param size 输入长度
         * @return 输入长度
         */
        protected int engineGetOutputSize(int size) {
            return size;
        }

        /**
         * 返回未初始化向量。
         *
         * @return 空值
         */
        protected byte[] engineGetIV() {
            return null;
        }

        /**
         * 返回未初始化参数。
         *
         * @return 空值
         */
        protected AlgorithmParameters engineGetParameters() {
            return null;
        }

        /**
         * 接受加密初始化。
         *
         * @param mode 工作模式
         * @param key 密钥
         * @param random 随机数源
         * @throws InvalidKeyException 接口声明的密钥错误
         */
        protected void engineInit(int mode, Key key, SecureRandom random)
                throws InvalidKeyException {
            // 初始化成功，使当前提供器负责实际加密。
        }

        /**
         * 接受带参数的加密初始化。
         *
         * @param mode 工作模式
         * @param key 密钥
         * @param params 算法参数
         * @param random 随机数源
         * @throws InvalidKeyException 接口声明的密钥错误
         */
        protected void engineInit(
                int mode, Key key, AlgorithmParameterSpec params, SecureRandom random)
                throws InvalidKeyException {
            // 初始化成功，使当前提供器负责实际加密。
        }

        /**
         * 接受带编码参数的加密初始化。
         *
         * @param mode 工作模式
         * @param key 密钥
         * @param params 算法参数
         * @param random 随机数源
         * @throws InvalidKeyException 接口声明的密钥错误
         */
        protected void engineInit(
                int mode, Key key, AlgorithmParameters params, SecureRandom random)
                throws InvalidKeyException {
            // 初始化成功，使当前提供器负责实际加密。
        }

        /**
         * 保留 SPI 输入更新入口。
         *
         * @param input 输入
         * @param offset 偏移
         * @param length 长度
         * @return 空值
         */
        protected byte[] engineUpdate(byte[] input, int offset, int length) {
            return null;
        }

        /**
         * 保留 SPI 输出更新入口。
         *
         * @param input 输入
         * @param offset 偏移
         * @param length 长度
         * @param output 输出
         * @param outputOffset 输出偏移
         * @return 零
         */
        protected int engineUpdate(
                byte[] input, int offset, int length, byte[] output, int outputOffset) {
            return 0;
        }

        /**
         * 保留 SPI 结束入口。
         *
         * @param input 输入
         * @param offset 偏移
         * @param length 长度
         * @return 本场景始终抛出异常
         * @throws BadPaddingException 模拟加密执行失败
         */
        protected byte[] engineDoFinal(byte[] input, int offset, int length)
                throws BadPaddingException {
            throw new BadPaddingException("测试故障");
        }

        /**
         * 保留 SPI 输出结束入口。
         *
         * @param input 输入
         * @param offset 偏移
         * @param length 长度
         * @param output 输出
         * @param outputOffset 输出偏移
         * @return 本场景始终抛出异常
         * @throws BadPaddingException 模拟加密执行失败
         */
        protected int engineDoFinal(
                byte[] input, int offset, int length, byte[] output, int outputOffset)
                throws BadPaddingException {
            throw new BadPaddingException("测试故障");
        }

    }

}
