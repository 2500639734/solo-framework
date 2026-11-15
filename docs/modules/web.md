# Web 开发

> 整合 Web 开发常用配置，各项功能可单独配置和扩展。

---

## 引入依赖

```xml
<dependency>
    <groupId>com.solo.framework</groupId>
    <artifactId>solo-framework-starter-web</artifactId>
    <version>${solo-framework.version}</version>
</dependency>
```

## 功能说明

web 依赖 core 和 common，接入后按 Spring Boot 自动配置装配各功能。可以通过配置、注解或自定义 Bean 调整各项功能。

| 功能 | 配置入口 | 默认行为 | 使用文档 |
|------|----------|----------|----------|
| Swagger / Knife4j | `web.swagger` | 开启 | [接口文档](../features/swagger.md) |
| FastJSON2 | `web.fastjson` | 使用 UTF-8 和默认读写特性 | [JSON 与字段脱敏](../features/json.md) |
| 统一响应 | `web.response` | 开启 | [统一响应](../features/response.md) |
| 全局异常 | `web.response` | 装配异常处理器 | [全局异常处理](../features/exceptions.md) |
| 参数校验 | 约束注解及校验分组 | 按接口声明执行 | [参数校验](../features/validation.md) |
| 用户上下文 | `web.user` | 开启，使用默认系统用户 | [用户与链路上下文](../features/trace-user.md) |
| TraceId | `web.trace` | 开启，请求头优先、缺省生成 UUID | [用户与链路上下文](../features/trace-user.md) |
| 国际化 | `web.internation` | 关闭 | [国际化](../features/internationalization.md) |
| 入站请求日志 | `web.request-logging` | 元信息开启，正文关闭 | [请求日志](../features/request-logging.md) |
| RestTemplate | `web.remote` | 开启，使用 OkHttp | [远程调用](../features/remote.md) |
| Excel、Cookie、响应头 | 工具调用参数 | 按需调用 | [Excel 与 HTTP 工具](../features/excel-http.md) |

配置统一放在 `solo.framework` 下。下面列出常用开关，详细配置见各功能文档。

```yaml
solo:
  framework:
    web:
      swagger:
        enabled: true
      response:
        enabled: true
      request-logging:
        enabled: true
        mode: interceptor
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
```

## 扩展方式

| 扩展入口 | 应用提供的类型 |
|----------|----------------|
| 登录用户解析 | `ISoloFrameworkUser` |
| 入站链路标识 | `ISoloFrameworkTraceId` |
| 统一响应及异常 | `ApiResponseAdvice` 子类或自定义处理器 |
| JSON 配置 | `FastJsonConfig`、`FastJsonHttpMessageConverter` |
| 国际化 | `MessageSource`、`LocaleResolver` |
| 远程调用 | `RestTemplate`、`ClientHttpRequestFactory`、HTTP 客户端及拦截器 |
| Filter 日志 | `HttpRequestLoggingFilter` 或命名注册 Bean |

各项功能的使用条件和示例见对应文档。HTTP 自动加解密通过独立的 [crypto 模块](crypto.md)接入，数据库能力通过 [mts 模块](mts.md)接入。


---

## 相关文档

- [快速开始](../quick-start.md)
- [模块总览](../modules.md)
- [功能导航](../features.md)
- [返回主文档](../../README.md)
