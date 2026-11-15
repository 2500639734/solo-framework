package com.solo.framework.crypto.configuration;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * HTTP 加解密模块的启用开关和请求大小配置。
 */
@Data
@ConfigurationProperties(prefix = "solo.framework.crypto")
public class CryptoProperties {

    /**
     * 模块装配开关。
     */
    private boolean enabled = true;

    /**
     * 密文请求及解密正文的最大字节数，默认一 MiB。
     */
    private int maxRequestBytes = 1024 * 1024;

}
