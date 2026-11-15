# 核心配置与上下文

`core` 保存应用运行信息，提供 Spring Bean、用户和 TraceId 上下文的访问方法，还包含环境查询、表达式解析及异步线程池工具。`web`、`mts`、`redis` 会传递引入这个模块。

## 引入依赖

```xml
<dependency>
    <groupId>com.solo.framework</groupId>
    <artifactId>solo-framework-starter-core</artifactId>
    <version>${solo-framework.version}</version>
</dependency>
```

## 功能说明

### 配置与运行信息

| 功能 | 使用入口 | 使用说明 |
| --- | --- | --- |
| 根配置 | `SoloFrameworkProperties` | `solo.framework` 根配置 |
| 应用运行信息 | `SoloFrameworkRuntimeInfo` | 应用名、框架版本、根配置和扫描范围 |
| 环境查询 | `EnvironmentUtils` | 激活环境、首个环境和环境名称匹配 |

### 上下文访问

| 功能 | 使用入口 | 使用说明 |
| --- | --- | --- |
| Spring Bean 查询 | `SoloFrameworkContextHolder` | 获取当前 Spring 上下文及 Bean |
| 链路上下文 | `SoloFrameworkTraceIdContextHolder` | 当前线程链路标识 |
| 用户上下文 | `SoloFrameworkUserContextHolder` | 当前线程 `LoginUser` |

### 注解与表达式工具

| 功能 | 使用入口 | 使用说明 |
| --- | --- | --- |
| 注解解析 | `MethodAnnotationUtils` | 实现方法、接口方法及类型的合并注解解析 |
| 表达式解析 | `SpringExpressionUtils` | 受信 SpEL 和模板表达式 |

### 异步执行工具

| 功能 | 使用入口 | 使用说明 |
| --- | --- | --- |
| 线程池上下文传播 | `ContextExecutorService` | 显式传播 TTL 和 MDC 的线程池包装器 |
| Spring 异步执行器 | `ManagedAsyncTaskExecutor` | Spring 异步执行器及关闭适配 |
| 线程池拒绝策略 | `CustomCallerRunsPolicy` | 带线程池状态日志的 CallerRunsPolicy |

## 默认行为与配置

### 上下文与运行信息

| 功能 | 默认行为 | 配置与用法 |
| --- | --- | --- |
| Spring 容器与扫描范围 | 应用启动时登记容器并读取扫描包 | 显式配置 `@ComponentScan`，或使用启动类所在包 |
| 应用运行信息 | 应用就绪后读取名称和框架版本 | `spring.application.name`、`solo.framework.version` |
| 用户和 TraceId 存储 | 保存当前线程设置的值 | Web 请求由 web 过滤器设置，其他调用自行设置和清理 |
| 环境查询 | 先取激活环境，再取 Spring 默认环境 | `spring.profiles.active` |

### 工具调用

| 功能 | 默认行为 | 配置与用法 |
| --- | --- | --- |
| 异步上下文传播 | 在使用包装后的执行器提交任务时生效 | 用 `ContextExecutorService` 包装应用线程池 |
| 注解与 SpEL | 调用工具方法时解析 | 通过方法参数传入注解类型或表达式 |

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

在 `application.yml` 中填写应用信息。

```yaml
spring:
  application:
    name: example-app

solo:
  framework:
    version: 1.0.0
```

| 配置项 | 默认行为 | 说明 |
| --- | --- | --- |
| `spring.application.name` | 运行信息中的应用名为空 | 应用显示名称 |
| `solo.framework.version` | 运行信息中的框架版本为空 | 应用记录的框架版本 |
| `spring.profiles.active` | 使用 Spring 默认环境 | 环境查询工具读取的激活环境 |

应用扫描范围优先取 `@ComponentScan` 指定的包，缺省时按 `@SpringBootApplication` 所在包推导。

## 上下文与环境

业务代码可以读取当前用户、TraceId，也可以按类型或名称查找 Spring Bean。

```java
ApplicationContext context = SoloFrameworkContextHolder.getApplicationContext();
ExampleService service = SoloFrameworkContextHolder.getBean(ExampleService.class);
String traceId = SoloFrameworkTraceIdContextHolder.getTraceId();
LoginUser<?> user = SoloFrameworkUserContextHolder.getUser();
```

用户及链路上下文基于 TransmittableThreadLocal。Web 请求期间的自动设置和清理见 [用户与链路上下文](../features/trace-user.md)。手动设置上下文的调用方需要在使用结束后清理。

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

已有线程池可以直接包装。提交任务时会保存调用线程的 TTL 和 MDC，任务执行结束后恢复工作线程原有的 MDC。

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

使用 Spring `@Async` 时，可按下面的方式注册执行器。线程数和队列容量按应用负载设置，示例使用 4 个核心线程、8 个最大线程和 100 个排队任务。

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

[快速开始](../quick-start.md) · [模块总览](../modules.md) · [功能导航](../features.md) · [返回主文档](../../README.md)
