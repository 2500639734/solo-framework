# 请求日志

> 配置请求和响应日志，选择记录方式及需要排除的接口和字段。

---


## 功能说明

请求日志使用 `solo.framework.web.request-logging` 配置。元信息入口可选择 MVC 拦截器或 Servlet Filter，正文日志由 `HttpBodyLoggingAdvice` 处理。

| 入口 | 记录时机 | 主要信息 |
|------|----------|----------|
| INTERCEPTOR | MVC 前置及完成阶段 | URL、方法、请求头、参数、用户和耗时 |
| FILTER | 同步或异步请求完成 | URI、方法、HTTP 状态、耗时、失败类型及请求副本 |
| 正文 Advice | 请求转换后、统一响应包装前 | 类型化请求对象和 Controller 返回对象 |

## 默认配置

```yaml
solo:
  framework:
    web:
      request-logging:
        enabled: true
        mode: interceptor
        log-user-info: true
        log-request-body: false
        log-response-body: false
        max-body-length: 20000
        max-cached-body-bytes: 65536
        exclude-headers: []
        exclude-params: []
        exclude-uris:
          - /swagger-ui/**
          - /swagger-resources/**
          - /swagger-resources
          - /v2/api-docs
          - /v3/api-docs
          - /doc.html
          - /webjars/**
          - /favicon.ico
          - /error
```

| 配置项 | 使用范围 |
|--------|----------|
| `enabled` | 元信息入口及正文 Advice 的总开关 |
| `mode` | INTERCEPTOR 或 FILTER，默认 INTERCEPTOR |
| `log-user-info` | 当前用户的代码和名称 |
| `log-request-body`、`log-response-body` | 请求、响应正文开关 |
| `max-body-length` | 过滤后日志的字符上限，非正值使用 20000 |
| `max-cached-body-bytes` | Filter 的 JSON 缓存字节上限，非正值使用 65536 |
| `exclude-headers`、`exclude-params` | 忽略大小写的排除名称 |
| `exclude-uris` | 完整路径或末尾 `/**` 前缀匹配 |

请求头副本首先过滤标准 HTTP 头及浏览器相关前缀。拦截器元信息中的常见凭证名称、正文副本中的敏感字段按各自规则过滤。

## Filter 模式

```yaml
solo:
  framework:
    web:
      request-logging:
        mode: filter
        log-request-body: true
```

Filter 在用户和链路过滤器之后执行。模式切换后，MVC 请求日志拦截器停止注册，正文 Advice 继续使用相同开关。

完成日志覆盖参数绑定失败、MVC 拦截器拒绝和下游异常。异步请求在完成阶段记录一次，使用请求保存的 MDC，并恢复回调线程原有 MDC。

```text
Filter请求完成, uri=/users, method=POST, status=200, duration=12ms, failureType=无, headers={}, params={}, body={...}
```

`failureType` 表示传播到 Filter 的异常类型，MVC 已处理的错误通过最终 HTTP 状态体现。

JSON 仅随业务读取过程有界缓存。未读完或缓存超限时使用固定标记，业务继续读取原始正文。表单使用 Servlet 参数，文件上传使用查询串。成功转换且已由 Advice 记录的正文使用去重标记。

绑定失败时，缓存副本按处理方法的输入模型识别 Jackson/FastJSON 名称、输入别名、忽略规则及写入专用字段。涉及字段脱敏规则时整体排除对应输入字段，无法确定映射的模型使用固定标记。

## 字段与接口排除

```yaml
solo:
  framework:
    web:
      request-logging:
        exclude-headers:
          - x-custom-secret
        exclude-params:
          - customCredential
```

`@NoRequestLogging` 支持方法、类和组合注解。字段或 getter 上的 `@NoRequestLoggingField` 从日志副本中排除对应属性。

```java
import com.solo.framework.web.annotation.NoRequestLoggingField;
import com.solo.framework.web.annotation.SensitiveFormat;
import lombok.Data;

/**
 * 声明日志字段规则的请求模型。
 */
@Data
public class AccountRequest {

    @NoRequestLoggingField
    private String privateValue;

    @SensitiveFormat(prefixKeep = 2, suffixKeep = 2)
    private String accountReference;

}
```

正文副本支持嵌套对象和列表，默认过滤 password、token、authorization、signature 等常见凭证名称。根文本、文件、流、二进制和序列化失败使用固定标记，长度限制在过滤后执行。应用通过排除名称、注解和接口排除表达业务敏感字段。

加解密接口的日志保护由 [crypto 模块](../modules/crypto.md)联动处理。响应字段的业务序列化规则见 [JSON 与字段脱敏](json.md)。

## 扩展方式

应用可提供 HttpBodyLoggingAdvice Bean 接管正文处理，提供 HttpRequestLoggingFilter Bean 接管 Filter 实例，或提供名为 `httpRequestLoggingFilterRegistration` 的注册 Bean 接管容器注册。

RestTemplate 出站日志使用独立的 `web.remote` 配置，说明见 [远程调用](remote.md)。


---

## 相关文档

- [Web 模块](../modules/web.md)
- [功能导航](../features.md)
- [快速开始](../quick-start.md)
- [返回主文档](../../README.md)
