# Web 开发

`solo-framework-starter-web` 用于 Spring MVC 应用，提供接口文档、统一响应、异常处理、参数校验、JSON、用户与链路上下文、请求日志和 HTTP 客户端。

## 引入依赖

在已有 Spring Boot 应用中添加以下依赖。完整的应用 POM 和启动类见[快速开始](../quick-start.md)。

```xml
<dependency>
    <groupId>com.solo.framework</groupId>
    <artifactId>solo-framework-starter-web</artifactId>
    <version>${solo-framework.version}</version>
</dependency>
```

`web` 会传递引入 `core` 和 `common`。需要数据库或 Redis 时，分别添加 `mts` 或 `redis`。

## 默认包含哪些功能

### 接口处理功能

| 功能 | 默认行为 | 使用文档 |
| --- | --- | --- |
| Swagger / Knife4j | 开启，按应用包扫描接口 | [接口文档](../features/swagger.md) |
| JSON | 使用 FastJSON2，UTF-8，日期格式为 `yyyy-MM-dd HH:mm:ss` | [JSON 与字段脱敏](../features/json.md) |
| 统一响应 | 开启，Controller 返回值包装为 ApiResponse | [统一响应](../features/response.md) |
| 全局异常处理 | 自动注册，业务错误保存在响应 code 中，默认 HTTP 状态为 200 | [全局异常处理](../features/exceptions.md) |
| 参数校验 | 通过模型约束及接口上的 `@Valid`、`@Validated` 使用 | [参数校验](../features/validation.md) |

### 上下文与日志功能

| 功能 | 默认行为 | 使用文档 |
| --- | --- | --- |
| 用户上下文 | 开启，默认用户为 system / 系统用户 | [用户与链路上下文](../features/trace-user.md) |
| TraceId | 开启，优先使用 X-Request-Id，缺省生成 UUID | [用户与链路上下文](../features/trace-user.md) |
| 入站日志 | 开启元信息日志，请求正文和响应正文默认关闭 | [请求日志](../features/request-logging.md) |
| RestTemplate | 开启，底层使用 OkHttp，开启 TraceId 透传和出站日志 | [远程调用](../features/remote.md) |

### HTTP 与文件功能

| 功能 | 默认行为 | 使用文档 |
| --- | --- | --- |
| 国际化 | 默认关闭 | [国际化](../features/internationalization.md) |
| Excel、Cookie、响应头工具 | 在业务代码中调用 | [Excel 与 HTTP 工具](../features/excel-http.md) |

## 编写一个接口

把 Controller 放在启动类所在包或其子包下。

```java
import java.util.Collections;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 查询应用运行状态。
 */
@RestController
public class StatusController {

    /**
     * 返回应用状态。
     *
     * @return 状态数据
     */
    @GetMapping("/status")
    public Map<String, String> status() {
        return Collections.singletonMap("status", "running");
    }

}
```

访问 `GET /status`，业务返回值会放入 `data` 字段，框架同时填写业务码、提示、TraceId 和时间戳。

```json
{
  "code": 0,
  "message": "请求成功",
  "data": {"status": "running"},
  "traceId": "example-trace-id",
  "timestamp": 1735200000000
}
```

Swagger UI 的默认地址为 `/swagger-ui/index.html`，Knife4j 为 `/doc.html`。

## 配置常用行为

下面的配置可放入 `application.yml`。示例关闭接口文档，启用 Filter 请求日志，并让异常返回对应的 HTTP 状态。

```yaml
solo:
  framework:
    web:
      swagger:
        enabled: false
      response:
        enabled: true
        wrapper-page: true
        show-valid-fail-field: true
        api-not-found-code: 404
        api-bad-request-code: 400
        api-error-code: 500
      request-logging:
        enabled: true
        mode: filter
        log-user-info: true
        log-request-body: false
        log-response-body: false
      user:
        enabled: true
      trace:
        enabled: true
      internation:
        enabled: false
      remote:
        enabled: true
        type: OK_HTTP
        enable-trace-id-propagation: true
        enable-request-logging: true
```

各功能的默认值、完整配置项和使用示例放在对应的功能文档中。配置前缀统一为 `solo.framework.web`。

### 接口与日志配置

| 配置组 | 配置说明 |
| --- | --- |
| `swagger` | 开关、扫描包、文档标题、版本及联系人 |
| `fastjson` | 字符集、媒体类型、日期格式、序列化与反序列化特性 |
| `response` | 响应包装、分页转换、校验字段名和异常 HTTP 状态 |
| `request-logging` | 日志模式、正文开关、长度限制及字段、路径排除 |

### 上下文与集成配置

| 配置组 | 配置说明 |
| --- | --- |
| `user`、`trace` | 用户和 TraceId 过滤器开关 |
| `internation` | 消息资源、编码、默认语言和语言保存方式 |
| `remote` | 客户端类型、连接池、超时、TraceId 透传和出站日志 |

## 接入业务用户和自定义响应

登录用户由 `ISoloFrameworkUser` 提供。实现该接口并注册为 Bean 后，请求中的用户信息及数据库审计字段会使用应用提供的用户。具体示例见[用户解析](../features/trace-user.md#用户解析)。

需要让某个接口返回自己的协议时，在方法或 Controller 上添加 `@NoApiResponse`。业务失败可抛出 `IErrorException`，错误码与公开提示由应用定义。示例分别见[统一响应](../features/response.md)和[全局异常处理](../features/exceptions.md)。

## 使用应用自己的组件

### 接口与日志组件

| 应用提供的 Bean | 使用说明 |
| --- | --- |
| `ISoloFrameworkUser` | 当前用户解析 |
| `ISoloFrameworkTraceId` | TraceId 解析 |
| `ApiResponseAdvice` 子类 | 统一响应及异常处理 |
| `FastJsonConfig` | JSON 读写规则，框架继续创建转换器并组合脱敏过滤器 |
| `FastJsonHttpMessageConverter` | JSON 消息转换器 |
| `HttpRequestLoggingFilter` | Filter 请求日志实现 |

### 国际化与远程调用组件

| 应用提供的 Bean | 使用说明 |
| --- | --- |
| `MessageSource`、`LocaleResolver` | 国际化消息与语言保存方式 |
| `RestTemplate` | 远程调用客户端及其拦截器 |
| `ClientHttpRequestFactory` | 远程调用的底层请求工厂 |

HTTP 自动加解密的接入方式见[crypto 模块](crypto.md)，分页和数据库操作见[mts 模块](mts.md)。

[功能导航](../features.md) · [快速开始](../quick-start.md) · [返回首页](../../README.md)
