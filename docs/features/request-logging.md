# 请求日志

Web Starter 默认记录入站请求日志。使用 `enabled` 统一控制，可配置字段排除和请求体长度限制。

## 记录方式

MVC 路由匹配后、接口处理前输出 `Http请求开始`，有当前用户时附带用户代码和名称。同步请求结束或异步请求完成时输出 `Http请求结束`，包含 URI、请求方法、HTTP 状态、耗时、请求头、参数和请求体。

请求在 MVC 路由匹配前被拒绝或处理结束时，由 Servlet Filter 记录结束日志。

## 默认配置

```yaml
solo:
  framework:
    web:
      request-logging:
        enabled: true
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
| `enabled` | `true`，开启 | 控制请求开始和结束日志 |

### 长度与字段排除

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `max-body-length` | `20000` | 过滤后文本的字符上限，非正值按 20000 处理 |
| `max-cached-body-bytes` | `65536` | Filter 的 JSON 缓存字节上限，非正值按 65536 处理 |
| `exclude-headers` | 空列表 | 按名称排除请求头，忽略大小写 |
| `exclude-params` | 空列表 | 按名称排除参数和正文副本字段，忽略大小写 |
| `exclude-uris` | 上方 YAML 中的路径列表 | 排除完整路径或末尾 `/**` 指定的路径前缀 |

设置 enabled=false 可关闭入站请求日志。Filter 由 `enabled` 控制。自定义 exclude-uris 时使用完整的排除列表。需要继续排除文档和静态资源路径时，把上面的默认路径一并填入。

请求头副本会过滤标准 HTTP 头、浏览器相关前缀及常见凭证名称。参数和正文副本按字段规则过滤。

## 日志示例

结束日志覆盖参数绑定失败、MVC 拦截器拒绝和下游异常。异步请求在完成阶段记录一次，使用请求保存的 MDC，并恢复回调线程原有 MDC。

```text
Http请求开始, uri=/items, method=POST
Http请求结束, uri=/items, method=POST, status=200, duration=12ms, headers={}, params={}, body = {"quantity":1}
```

无正文或正文未完整读取时显示 `body = {}`。表单记录 Servlet 参数，文件上传记录查询参数。消息转换成功时，结束日志使用 Advice 提供的请求正文副本。缺少该副本时，结束日志从最多 `max-cached-body-bytes` 字节的 JSON 缓存取值。缓存超限时显示“请求体缓存已超限”，业务仍可读取完整正文。

返回 404 时，`params` 记录容器可读取的查询参数和表单文本字段，`body` 可在现有缓存上限内补读 JSON。未匹配到 Controller 时，JSON 根据通用敏感字段名单和 `exclude-params` 过滤。文件内容不进入日志。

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
