# HTTP 自动加解密

> 通过接口注解配置请求解密和响应加密，支持自定义协议。

---

## 引入依赖

```xml
<dependency>
    <groupId>com.solo.framework</groupId>
    <artifactId>solo-framework-starter-crypto</artifactId>
    <version>${solo-framework.version}</version>
</dependency>
```

## 功能说明

crypto 依赖 web，使用 `@DecryptRequest`、`@EncryptResponse` 选择需要保护的接口。注解可用于方法、类型和组合注解，消息处理由 `HttpCryptoProvider` 扩展。

| 入口 | 职责 |
|------|------|
| `@DecryptRequest` | 消息转换前读取密文信封并替换请求正文 |
| `@EncryptResponse` | 把返回对象的 JSON 加密为响应信封 |
| `HttpCryptoProvider` | 应用的请求解密及响应加密协议 |
| `RsaHttpCryptoProvider` | RSA 分段协议实现 |
| `HttpCryptoAdvice` | 对接 MVC 请求和响应消息转换器 |
| `CryptoEndpointInterceptor` | 业务执行前检查处理器和响应类型 |

## 默认配置

```yaml
solo:
  framework:
    crypto:
      enabled: true
      max-request-bytes: 1048576
```

模块开启后注册端点保护，应用提供 `HttpCryptoProvider` 时装配消息处理器。已标注接口需要可用的协议处理器。请求大小上限同时约束密文请求及解密正文，默认一 MiB，配置值需要大于零。自定义 `HttpCryptoAdvice` Bean 优先使用应用实例。

## 配置协议处理器

RSA 处理器接收应用的密钥解析函数。下面示例由应用提供 `PrivateKey`、`PublicKey` Bean，框架复用解析后的密钥。

```java
import com.solo.framework.crypto.spi.HttpCryptoProvider;
import com.solo.framework.crypto.spi.RsaHttpCryptoProvider;
import java.security.PrivateKey;
import java.security.PublicKey;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 示例 HTTP 加解密协议配置。
 */
@Configuration
public class HttpCryptoConfiguration {

    /**
     * 使用应用提供的 RSA 密钥创建协议处理器。
     *
     * @param privateKey 请求解密私钥
     * @param publicKey 响应加密公钥
     * @return HTTP 加解密处理器
     */
    @Bean
    public HttpCryptoProvider httpCryptoProvider(PrivateKey privateKey, PublicKey publicKey) {
        return new RsaHttpCryptoProvider(headers -> privateKey, headers -> publicKey);
    }

}
```

解析函数接收 `HttpHeaders`，应用可按请求选择对应密钥。身份解析、密钥来源和密钥生命周期由应用管理。

## 接口使用

```java
import com.solo.framework.crypto.annotation.DecryptRequest;
import com.solo.framework.crypto.annotation.EncryptResponse;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/**
 * 使用密文信封传输 JSON 的示例接口。
 */
@RestController
public class EncryptedController {

    /**
     * 读取解密正文并返回加密响应。
     *
     * @param request 解密后的 JSON 对象
     * @return 业务响应对象
     */
    @DecryptRequest
    @EncryptResponse
    @PostMapping("/encrypted")
    public Map<String, Object> submit(@RequestBody Map<String, Object> request) {
        return request;
    }

}
```

请求和响应使用相同的信封字段，实际密文按应用协议生成。

```json
{
  "encryptData": "base64-ciphertext"
}
```

请求信封需要包含非空字符串密文。请求解密后按 JSON 交给原消息转换器，长度头同步为解密正文长度。响应加密使用独立信封，跳过统一响应包装，并适配对象、字符串和字节转换器。

## 响应类型与失败处理

加密响应需要声明明确 JSON 类型。HttpEntity、Callable、DeferredResult、CompletionStage 和 WebAsyncTask 包装会逐层展开检查。未解析的 Object、void、资源、输入流、字符流及流式响应会在业务执行前拒绝，循环包装类型同样拒绝。

RSA 处理器使用 `RSA/ECB/PKCS1Padding`，根据密钥实际模数计算分段长度，密文使用 Base64。应用可替换 `HttpCryptoProvider` 实现其他算法和传输协议。

请求解密失败使用固定业务错误 `-5`，响应加密失败使用 `-1`。加解密注解同时排除框架请求日志，受保护请求的转换与校验错误使用固定公开提示，框架异常日志只记录异常类型。


---

## 相关文档

- [快速开始](../quick-start.md)
- [模块总览](../modules.md)
- [功能导航](../features.md)
- [返回主文档](../../README.md)
