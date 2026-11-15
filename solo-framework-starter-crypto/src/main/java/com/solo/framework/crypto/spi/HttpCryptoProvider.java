package com.solo.framework.crypto.spi;

import org.springframework.http.HttpHeaders;

/**
 * HTTP 加解密扩展点，应用负责密钥选择和算法协议。
 */
public interface HttpCryptoProvider {

    /**
     * 解密请求信封中的密文。
     *
     * @param ciphertext 密文
     * @param headers 请求头，供应用选择密钥
     * @return UTF-8 请求正文
     */
    byte[] decrypt(String ciphertext, HttpHeaders headers);

    /**
     * 加密 Controller 返回对象的 JSON 字节。
     *
     * @param plaintext UTF-8 JSON 字节
     * @param headers 请求头，供应用选择密钥
     * @return 信封中的密文
     */
    String encrypt(byte[] plaintext, HttpHeaders headers);

}
