# 请求日志

Web Starter 默认记录接口的请求元信息和耗时。请求正文、响应正文各有独立开关，默认关闭。需要记录正文时，可配置排除字段和长度限制。

## 选择记录方式

| 方式 | 记录时机 | 内容 |
|------|----------|------|
| INTERCEPTOR，默认 | MVC 请求开始和完成时 | URL、方法、头、参数、用户及耗时 |
| FILTER | 同步或异步请求完成时 | URI、方法、HTTP 状态、耗时、异常类型及请求副本 |
| 正文日志 | 请求转换后、响应包装前 | 接口的输入对象及返回对象，使用独立开关 |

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

配置前缀为 `solo.framework.web.request-logging`。

### 记录入口

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `enabled` | `true`，开启 | 请求元信息和正文日志的总开关 |
| `mode` | `INTERCEPTOR` | 元信息使用 MVC 拦截器，可选 FILTER |

### 记录内容

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `log-user-info` | `true`，开启 | 记录当前用户代码和名称 |
| `log-request-body` | `false`，关闭 | 记录转换后的请求正文 |
| `log-response-body` | `false`，关闭 | 记录 Controller 返回对象 |

### 长度与字段排除

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `max-body-length` | `20000` | 过滤后文本的字符上限，非正值按 20000 处理 |
| `max-cached-body-bytes` | `65536` | Filter 的 JSON 缓存字节上限，非正值按 65536 处理 |
| `exclude-headers` | 空列表 | 按名称排除请求头，忽略大小写 |
| `exclude-params` | 空列表 | 按名称排除参数和正文副本字段，忽略大小写 |
| `exclude-uris` | 上方 YAML 中的路径列表 | 排除完整路径或末尾 `/**` 指定的路径前缀 |

设置 enabled=false 可关闭入站请求日志。自定义 exclude-uris 时使用完整的排除列表。需要继续排除文档和静态资源路径时，把上面的默认路径一并填入。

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

Filter 最多缓存 max-cached-body-bytes 指定的 JSON 字节数。超限时日志显示“请求体缓存已超限”，业务仍可读取完整正文。表单记录 Servlet 参数，文件上传记录查询参数。成功转换的正文由 Advice 记录后，Filter 会注明“已记录转换后正文”。

参数绑定失败时，Filter 会根据接口输入模型过滤缓存中的 JSON，识别 Jackson、FastJSON 的字段名、别名及忽略规则。带有脱敏注解的输入字段会整体排除，无法确定输入模型时记录隐藏提示。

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

正文副本支持嵌套对象和列表，默认过滤 password、token、authorization、signature 等常见凭证名称。文本、文件、流和二进制内容会记录隐藏提示。长度限制在字段过滤后执行，业务敏感字段可通过排除名称、字段注解或接口注解隐藏。

加解密接口的日志保护由 [crypto 模块](../modules/crypto.md)联动处理。响应字段的业务序列化规则见 [JSON 与字段脱敏](json.md)。

## 扩展方式

应用可提供 HttpBodyLoggingAdvice Bean 接管正文处理，提供 HttpRequestLoggingFilter Bean 接管 Filter 实例，或提供名为 `httpRequestLoggingFilterRegistration` 的注册 Bean 接管容器注册。

RestTemplate 出站日志使用独立的 `web.remote` 配置，说明见 [远程调用](remote.md)。

[Web 模块](../modules/web.md) · [功能导航](../features.md) · [快速开始](../quick-start.md) · [返回主文档](../../README.md)
