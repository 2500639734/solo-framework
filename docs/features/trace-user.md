# 用户与链路上下文

> 在请求中获取当前用户和 TraceId，并将 TraceId 传递到日志和远程调用。

---


## 功能说明

框架使用两个 Servlet Filter 管理请求作用域。用户过滤器先执行，链路过滤器随后执行，日志及业务处理可读取已建立的上下文。

| 组件 | 用途 |
|------|------|
| `ISoloFrameworkUser` | 应用提供当前登录用户 |
| `LoginUser` | 用户标识、名称、租户标识及附加数据 |
| `SoloFrameworkUserContextHolder` | 当前线程用户 |
| `ISoloFrameworkTraceId` | 应用选择请求的链路标识 |
| `SoloFrameworkTraceIdContextHolder` | 当前线程 TraceId |
| `RestTemplateTraceIdInterceptor` | 出站请求的 X-Request-Id 透传 |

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

用户及链路开关控制各自过滤器装配，remote 的透传开关控制框架 RestTemplate 拦截器。

## 用户解析

应用未提供 ISoloFrameworkUser 时使用默认解析器，用户代码为 `system`、名称为 `系统用户`、企业标识为 `0`。应用提供该接口的 Bean 后，过滤器使用应用的登录用户解析逻辑。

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

认证、用户有效性和租户身份由应用的会话逻辑处理。`DefaultMetaObjectHandler` 与请求用户日志从同一用户上下文读取信息。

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


---

## 相关文档

- [Web 模块](../modules/web.md)
- [功能导航](../features.md)
- [快速开始](../quick-start.md)
- [返回主文档](../../README.md)
