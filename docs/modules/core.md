# 核心配置与上下文

> 负责框架配置和运行时上下文，提供环境查询、表达式和线程池工具。

---

## 引入依赖

```xml
<dependency>
    <groupId>com.solo.framework</groupId>
    <artifactId>solo-framework-starter-core</artifactId>
    <version>${solo-framework.version}</version>
</dependency>
```

## 功能说明

| 入口 | 职责 |
|------|------|
| `SoloFrameworkProperties` | `solo.framework` 根配置 |
| `SoloFrameworkContextHolder` | 获取当前 Spring 上下文及 Bean |
| `SoloFrameworkRuntimeInfo` | 应用名、框架版本、根配置和扫描范围 |
| `SoloFrameworkTraceIdContextHolder` | 当前线程链路标识 |
| `SoloFrameworkUserContextHolder` | 当前线程 `LoginUser` |
| `EnvironmentUtils` | 激活环境、首个环境和环境名称匹配 |
| `MethodAnnotationUtils` | 实现方法、接口方法及类型的合并注解解析 |
| `SpringExpressionUtils` | 受信 SpEL 和模板表达式 |
| `ContextExecutorService` | 显式传播 TTL 和 MDC 的线程池包装器 |
| `ManagedAsyncTaskExecutor` | Spring 异步执行器及关闭适配 |
| `CustomCallerRunsPolicy` | 带线程池状态日志的 CallerRunsPolicy |

## 配置接入

应用使用 web 模块时，框架根配置由 Web 自动配置注册。单独使用 core 或依赖 core 的非 Web 组合时，在应用配置类中注册根属性。

```java
import com.solo.framework.core.properties.SoloFrameworkProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 非 Web 应用的框架根配置。
 */
@Configuration
@EnableConfigurationProperties(SoloFrameworkProperties.class)
public class FrameworkConfiguration {

}
```

应用就绪监听器读取以下环境属性并保存运行信息。

```yaml
spring:
  application:
    name: example-app

solo:
  framework:
    version: 1.0.0
```

应用扫描范围优先取 `@ComponentScan` 的显式包配置，缺省时按 `@SpringBootApplication` 所在包推导。

## 上下文与环境

上下文初始化器登记 Spring 容器，直接子容器可以接管父容器的上下文引用。Bean 查询通过已登记的容器执行。

```java
ApplicationContext context = SoloFrameworkContextHolder.getApplicationContext();
ExampleService service = SoloFrameworkContextHolder.getBean(ExampleService.class);
String traceId = SoloFrameworkTraceIdContextHolder.getTraceId();
LoginUser<?> user = SoloFrameworkUserContextHolder.getUser();
```

用户及链路上下文基于 TransmittableThreadLocal。Web 请求期间的自动设置和清理见 [用户与链路上下文](../features/trace-user.md)。手动设置上下文的调用方需要在作用域结束时清理。

`EnvironmentUtils.getActiveProfiles()` 优先读取激活环境，未配置时回退到 Spring 默认环境。`getActiveProfile()` 返回首项，激活和默认环境均为空时返回 `unknown`。`isProfile(name)` 忽略大小写匹配全部激活环境。

## 注解与表达式

`MethodAnnotationUtils.getAnnotation(method, targetClass, annotationType)` 按实现方法、接口方法、目标类型的顺序查找合并注解。

`SpringExpressionUtils.parse(method, args, expression, targetType)` 支持以下输入。

| 输入 | 解析方式 |
|------|----------|
| `#p0`、`#a0` | 方法参数 |
| `'prefix:' + #p0` | 直接 SpEL |
| `@beanName` | 当前容器 Bean |
| `T(java.lang.Math).abs(-1)` | 静态类型表达式 |
| `prefix-#{#p0}` | 模板表达式 |
| 普通字符串 | 转换为目标类型 |
| 空表达式 | 返回 null |

表达式应来自应用代码或受信配置。

## 异步任务

`ContextExecutorService` 在提交时捕获 MDC，将 TTL 上下文交给包装执行器传播。任务结束后恢复工作线程原有 MDC，调用方执行任务的拒绝策略同样遵守恢复规则。

以下片段用于显式包装已有线程池。

```java
ExecutorService raw = Executors.newFixedThreadPool(4);
ExecutorService executor = new ContextExecutorService(raw);

try {
    // 任务读取提交线程的链路上下文。
    Future<String> result = executor.submit(
            SoloFrameworkTraceIdContextHolder::getTraceId);
} finally {
    executor.shutdown();
}
```

包装器的关闭操作会传递给底层线程池。`ManagedAsyncTaskExecutor` 可将该包装器适配为 Spring `@Async` 执行器，应用自行选择线程数、队列和异步配置。

```java
import com.solo.framework.core.thread.ContextExecutorService;
import com.solo.framework.core.thread.CustomCallerRunsPolicy;
import com.solo.framework.core.thread.ManagedAsyncTaskExecutor;
import java.util.concurrent.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * 显式配置上下文传播和线程池生命周期。
 */
@Configuration
@EnableAsync
public class AsyncConfiguration {

    /**
     * 创建供 Spring 异步方法使用的执行器。
     *
     * @return 容器管理的异步执行器
     */
    @Bean
    public ManagedAsyncTaskExecutor taskExecutor() {
        ExecutorService raw = new ThreadPoolExecutor(
                4, 8, 60, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(100),
                new CustomCallerRunsPolicy("application-async"));
        return new ManagedAsyncTaskExecutor(new ContextExecutorService(raw));
    }

}
```

容器关闭时 ManagedAsyncTaskExecutor 关闭底层执行器。CustomCallerRunsPolicy 在线程池饱和时记录状态并让调用线程执行任务，线程池关闭后的行为沿用 CallerRunsPolicy。


---

## 相关文档

- [快速开始](../quick-start.md)
- [模块总览](../modules.md)
- [功能导航](../features.md)
- [返回主文档](../../README.md)
