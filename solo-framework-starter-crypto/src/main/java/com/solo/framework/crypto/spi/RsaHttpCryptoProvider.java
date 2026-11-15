package com.solo.framework.crypto.spi;

import java.io.ByteArrayOutputStream;
import java.security.*;
import java.security.interfaces.RSAKey;
import java.util.Base64;
import java.util.function.Function;
import javax.crypto.Cipher;
import org.springframework.http.HttpHeaders;

/**
 * 与来源 RSA 分段协议兼容的可选处理器，密钥由应用按请求选择。
 */
public class RsaHttpCryptoProvider implements HttpCryptoProvider {

    private final Function<HttpHeaders, PrivateKey> privateKeys;
    private final Function<HttpHeaders, PublicKey> publicKeys;

    /**
     * 创建显式使用 RSA/ECB/PKCS1Padding 的兼容处理器。
     *
     * @param privateKeys 请求解密私钥解析器
     * @param publicKeys 响应加密公钥解析器
     */
    public RsaHttpCryptoProvider(
            Function<HttpHeaders, PrivateKey> privateKeys,
            Function<HttpHeaders, PublicKey> publicKeys) {
        this.privateKeys = privateKeys;
        this.publicKeys = publicKeys;
    }

    /**
     * 使用应用选择的私钥解密请求密文，失败时返回固定错误。
     *
     * @param ciphertext 文本参数
     * @param headers 当前方法使用的 headers
     * @return 解密后的正文 UTF-8 字节
     */
    @Override
    public byte[] decrypt(String ciphertext, HttpHeaders headers) {
        try {
            return process(
                    Cipher.DECRYPT_MODE,
                    Base64.getDecoder().decode(ciphertext),
                    privateKeys.apply(headers));
        } catch (Exception e) {
            throw new IllegalArgumentException("RSA 解密失败");
        }
    }

    /**
     * 使用应用选择的公钥加密响应 JSON，失败时返回固定错误。
     *
     * @param plaintext 当前方法使用的 plaintext
     * @param headers 当前方法使用的 headers
     * @return Base64 编码的 RSA 分段密文
     */
    @Override
    public String encrypt(byte[] plaintext, HttpHeaders headers) {
        try {
            return Base64.getEncoder()
                    .encodeToString(
                            process(Cipher.ENCRYPT_MODE, plaintext, publicKeys.apply(headers)));
        } catch (Exception e) {
            throw new IllegalArgumentException("RSA 加密失败");
        }
    }

    /**
     * 根据实际模数确定分段长度，避免固定密钥长度假设。
     *
     * @param mode 加密或解密模式
     * @param data 输入字节
     * @param key 应用选择的 RSA 密钥
     * @return 处理后的字节
     * @throws GeneralSecurityException 算法或密钥无效时抛出
     */
    private byte[] process(int mode, byte[] data, Key key) throws GeneralSecurityException {
        // 分段大小由实际模数决定，避免固定密钥长度假设。
        int modulus = (((RSAKey) key).getModulus().bitLength() + 7) / 8;
        int block = mode == Cipher.ENCRYPT_MODE ? modulus - 11 : modulus;

        // 解密输入必须包含完整 RSA 块，提前拒绝无效长度。
        if (block <= 0
                || mode == Cipher.DECRYPT_MODE
                        && (data.length == 0 || data.length % modulus != 0)) {
            throw new IllegalArgumentException("RSA 数据长度无效");
        }

        // 按明确声明的兼容算法初始化处理器。
        Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        cipher.init(mode, key);

        // 收集分块结果，直到本次输入处理完成。
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        int offset = 0;

        do {
            int length = Math.min(block, data.length - offset);
            byte[] result = cipher.doFinal(data, offset, length);
            output.write(result, 0, result.length);
            offset += length;
        } while (offset < data.length);

        return output.toByteArray();
    }

}
