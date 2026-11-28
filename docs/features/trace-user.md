# 用户与链路上下文

Web Starter 默认管理请求用户和 TraceId，应用可提供业务用户解析器。业务代码、响应、数据库审计和日志可以读取同一份上下文，请求结束后自动清理。

## 功能说明

框架使用两个 Servlet Filter 管理每次请求的上下文。用户过滤器先执行，链路过滤器随后执行，日志及业务处理可读取已建立的上下文。用户解析器返回空时，用户上下文为空，请求日志跳过用户信息。

### 用户信息

| 功能 | 使用入口 | 使用说明 |
| --- | --- | --- |
| 用户解析 | `ISoloFrameworkUser` | 应用提供当前登录用户 |
| 用户数据模型 | `LoginUser` | 用户标识、名称、租户标识及附加数据 |
| 用户信息读取 | `SoloFrameworkUserContextHolder` | 当前线程用户 |

### 链路标识

| 功能 | 使用入口 | 使用说明 |
| --- | --- | --- |
| 链路标识解析 | `ISoloFrameworkTraceId` | 应用选择请求的链路标识 |
| 链路标识读取 | `SoloFrameworkTraceIdContextHolder` | 当前线程 TraceId |
| 出站链路透传 | `RestTemplateTraceIdInterceptor` | 出站请求的 X-Request-Id 透传 |

## 默认配置

```yaml
solo:
  framework:
    web:
      user:
        enabled: true
      trace:
        enabled: true
      remote:
        enable-trace-id-propagation: true
```

| 配置项 | 默认值 | 说明 |
|--------|--------|------|
| `solo.framework.web.user.enabled` | `true`，开启 | 注册用户过滤器，缺少应用解析器时使用默认系统用户 |
| `solo.framework.web.trace.enabled` | `true`，开启 | 注册 TraceId 解析器和过滤器 |
| `solo.framework.web.remote.enable-trace-id-propagation` | `true`，开启 | 为框架 RestTemplate 添加 TraceId 透传 |

将对应开关设为 false 可关闭该项自动配置。自定义解析器通过下面的 Bean 方式提供。

## 用户解析

应用提供 `ISoloFrameworkUser` Bean 后，过滤器使用该解析器建立登录用户上下文。未提供解析器时，默认用户代码为 `system`、名称为 `系统用户`、企业标识为 `0`。业务解析器返回空时，上下文为空，框架跳过请求用户日志。

下面配置将应用自己的 `UserSessionService.currentUser()` 适配为框架用户来源，该方法应返回 LoginUser。

```java
import com.solo.framework.core.user.ISoloFrameworkUser;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 应用用户会话与框架上下文的适配配置。
 */
@Configuration
public class UserContextConfiguration {

    /**
     * 使用业务会话解析当前用户。
     *
     * @param sessions 应用的会话服务
     * @return 用户解析器
     */
    @Bean
    public ISoloFrameworkUser soloFrameworkUser(UserSessionService sessions) {
        return sessions::currentUser;
    }

}
```

解析器在 MVC 拦截器之前执行。通过 `RequestContextHolder` 读取 Servlet 请求的应用应注册 `RequestContextListener`，使请求在过滤器执行前可用。

```java
/**
 * 在 Servlet 请求进入过滤器前绑定 Spring 请求上下文。
 *
 * @return 请求上下文监听器
 */
@Bean
public org.springframework.web.context.request.RequestContextListener requestContextListener() {
    return new org.springframework.web.context.request.RequestContextListener();
}
```

该 Bean 方法放在上述 `UserContextConfiguration` 中。认证、用户有效性和租户身份由应用的会话逻辑处理。`DefaultMetaObjectHandler` 与请求用户日志从同一用户上下文读取信息。

## TraceId 规则

1. 默认解析器优先读取请求头 `X-Request-Id`。
2. 请求头为空或空白时生成 UUID。
3. 过滤器写入 `SoloFrameworkTraceIdContextHolder` 及 MDC 的 `traceId`。
4. 请求结束后在 finally 中清理当前线程数据。

应用可提供 `ISoloFrameworkTraceId` Bean 自定义解析方式。统一响应从链路上下文填写 `traceId` 字段。

框架 RestTemplate 出站调用读取当前 TraceId 并写入 `X-Request-Id`。当前上下文为空时，为该次出站请求生成 UUID。

## 业务读取与日志

```java
String traceId = SoloFrameworkTraceIdContextHolder.getTraceId();
LoginUser<?> user = SoloFrameworkUserContextHolder.getUser();
```

应用的 Logback pattern 可通过 MDC 输出链路标识。

```xml
<configuration>
    <appender name="CONSOLE" class="ch.qos.logback.core.ConsoleAppender">
        <encoder>
            <pattern>%d{yyyy-MM-dd HH:mm:ss} [%thread] [%X{traceId}] %-5level %logger{36} - %msg%n</pattern>
        </encoder>
    </appender>
    <root level="INFO">
        <appender-ref ref="CONSOLE"/>
    </root>
</configuration>
```

## 异步传播

上下文基于 TransmittableThreadLocal。应用线程池通过 `ContextExecutorService` 显式包装后，任务使用提交时的 TTL/MDC，上下文恢复和关闭规则见 [core 模块](../modules/core.md)。

Filter 请求日志在同步或异步完成时使用请求保存的 MDC 快照。应用的其他异步任务按自己的执行器配置传播上下文。

[Web 模块](../modules/web.md) · [功能导航](../features.md) · [快速开始](../quick-start.md) · [返回主文档](../../README.md)
