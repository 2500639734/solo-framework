# HTTP 自动加解密

`solo-framework-starter-crypto` 为 Spring MVC 接口提供请求解密和响应加密。应用选择加解密协议，再通过 `@DecryptRequest`、`@EncryptResponse` 指定需要处理的接口。

## 引入依赖

```xml
<dependency>
    <groupId>com.solo.framework</groupId>
    <artifactId>solo-framework-starter-crypto</artifactId>
    <version>${solo-framework.version}</version>
</dependency>
```

该模块会传递引入 `web`、`core` 和 `common`，可直接使用 Web 的响应、校验和链路能力。

## 配置协议处理器

框架通过 HttpCryptoProvider 调用应用的协议，内置 RsaHttpCryptoProvider 使用 RSA 分段处理。下面示例从应用配置读取 PKCS#8 私钥和 X.509 公钥，均使用 Base64 编码。

```yaml
app:
  http-crypto:
    private-key: ${HTTP_CRYPTO_PRIVATE_KEY}
    public-key: ${HTTP_CRYPTO_PUBLIC_KEY}

solo:
  framework:
    crypto:
      enabled: true
      max-request-bytes: 1048576
```

`app.http-crypto` 为示例应用配置，密钥通过环境变量提供。注册协议处理器。

```java
import com.solo.framework.crypto.spi.HttpCryptoProvider;
import com.solo.framework.crypto.spi.RsaHttpCryptoProvider;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * RSA HTTP 加解密配置。
 */
@Configuration
public class HttpCryptoConfiguration {

    /**
     * 解析应用配置的密钥并创建协议处理器。
     *
     * @param environment 应用配置
     * @return RSA 协议处理器
     * @throws Exception 密钥格式或算法无效时抛出
     */
    @Bean
    public HttpCryptoProvider httpCryptoProvider(Environment environment) throws Exception {
        KeyFactory factory = KeyFactory.getInstance("RSA");
        byte[] privateBytes = Base64.getDecoder().decode(
                environment.getRequiredProperty("app.http-crypto.private-key"));
        byte[] publicBytes = Base64.getDecoder().decode(
                environment.getRequiredProperty("app.http-crypto.public-key"));
        PrivateKey privateKey = factory.generatePrivate(new PKCS8EncodedKeySpec(privateBytes));
        PublicKey publicKey = factory.generatePublic(new X509EncodedKeySpec(publicBytes));
        return new RsaHttpCryptoProvider(headers -> privateKey, headers -> publicKey);
    }

}
```

private-key 配置服务端的请求解密私钥，客户端使用对应公钥加密请求。public-key 配置客户端的响应加密公钥，客户端使用自己的对应私钥解密响应。两个方向分别配置匹配的密钥。密钥解析函数会收到请求头，可据此选择对应的应用密钥。

## 标记接口

```java
import com.solo.framework.crypto.annotation.DecryptRequest;
import com.solo.framework.crypto.annotation.EncryptResponse;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 加密传输的提交接口。
 */
@RestController
public class EncryptedController {

    /**
     * 接收解密后的业务数据，返回加密响应。
     *
     * @param request 业务数据
     * @return 业务结果
     */
    @DecryptRequest
    @EncryptResponse
    @PostMapping("/encrypted")
    public Map<String, Object> submit(@RequestBody Map<String, Object> request) {
        return request;
    }

}
```

客户端以 JSON 信封提交请求。

```json
{
  "encryptData": "base64-ciphertext"
}
```

`encryptData` 的值由客户端按协议加密生成。框架读取密文、解密为 UTF-8 JSON，再把结果交给消息转换器，Controller 收到的是普通业务对象。

响应也使用 encryptData 信封。标注 `@EncryptResponse` 后，Controller 返回对象先转为 JSON，再加密写入信封。该信封直接作为 HTTP 响应输出。

## 配置项与默认行为

前缀为 `solo.framework.crypto`。

| 配置项 | 默认值 | 说明 |
|--------|--------|------|
| `enabled` | `true`，开启 | 注册加解密端点检查，存在 HttpCryptoProvider 时创建消息处理器 |
| `max-request-bytes` | `1048576` | 密文请求和解密后正文的字节上限，各自最多 1 MiB，必须大于零 |

引入模块后，普通接口继续按自己的协议处理。为接口添加注解后生效，已标注接口在执行前会检查协议处理器是否可用。

| 功能 | 注解 | 使用说明 |
| --- | --- | --- |
| 请求解密 | `@DecryptRequest` | 在请求消息转换前解密 JSON 正文 |
| 响应加密 | `@EncryptResponse` | 在写出响应前加密 Controller 返回对象 |

注解支持方法、Controller 类型和组合注解，可以只选择请求解密或响应加密。配置 `enabled=false` 可关闭模块自动配置。

## RSA 协议

内置处理器使用 `RSA/ECB/PKCS1Padding`，分段长度根据密钥实际模数计算。每个明文分段最多为“模数字节数减 11”，每个密文分段为完整模数字节数。所有密文分段拼接后进行 Base64 编码。

加密前的业务数据为 UTF-8 JSON。客户端和服务端需要使用一致的信封、编码、填充方式和分段规则。

需要使用其他协议时，实现 HttpCryptoProvider 并注册为 Bean。

| 功能 | 使用入口 | 输入 | 返回值 |
| --- | --- | --- | --- |
| 请求解密 | `decrypt(ciphertext, headers)` | 信封中的密文、请求头 | UTF-8 JSON 正文字节 |
| 响应加密 | `encrypt(plaintext, headers)` | 业务对象的 UTF-8 JSON 字节、请求头 | 写入 encryptData 的密文字符串 |

## 响应类型和错误处理

加密接口应声明明确的 JSON 返回类型，例如 Map 或业务 DTO。ResponseEntity、HttpEntity、Callable、DeferredResult、CompletionStage 和 WebAsyncTask 会按内部泛型继续检查。

声明为 Object、void、资源、输入流、字符流或流式响应的加密接口，会在业务方法执行前返回错误。请求大小超限、信封无效和请求解密失败的业务码为 -5，响应加密失败为 -1。缺少协议处理器时返回 -1。

加解密接口自动排除框架请求日志。正文转换或校验失败使用固定公开提示，相关框架异常日志记录异常类型。

应用可提供自己的 HttpCryptoAdvice Bean 调整消息处理；密钥读取、选择和生命周期由应用的密钥管理方式决定。

[Web 开发](web.md) · [请求日志](../features/request-logging.md) · [返回首页](../../README.md)
