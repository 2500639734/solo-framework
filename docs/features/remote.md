# 远程调用

Web Starter 默认提供 RestTemplate，底层使用 OkHttp。也可以切换到 Apache HttpClient，配置超时、连接池、TraceId 透传和出站日志。

## 默认配置

配置前缀为 `solo.framework.web.remote`。

```yaml
solo:
  framework:
    web:
      remote:
        enabled: true
        type: OK_HTTP
        enable-trace-id-propagation: true
        enable-request-logging: true
        connection-pool:
          max-total: 200
          max-per-route: 50
          time-to-live: 900000
          connection-request-timeout: 5000
          evict-idle-connections: 60000
        timeout:
          connect-timeout: 5000
          read-timeout: 30000
          write-timeout: 30000
        request-logging:
          max-response-body-length: 2048
```

超时和连接池时间参数使用毫秒，响应日志长度按字符截断，非正长度表示完整响应文本。

### 启用与客户端选择

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `enabled` | `true`，开启 | 创建框架远程调用组件 |
| `type` | `OK_HTTP` | 底层客户端，可选 HTTP_CLIENT |

### 超时

| 配置项 | 默认值 | OkHttp | Apache HttpClient |
| --- | --- | --- | --- |
| `timeout.connect-timeout` | `5000` | 连接超时 | 连接超时 |
| `timeout.read-timeout` | `30000` | 读取超时 | Socket 读取超时 |
| `timeout.write-timeout` | `30000` | 写入超时 | — |

### 连接池

| 配置项 | 默认值 | OkHttp | Apache HttpClient |
| --- | --- | --- | --- |
| `connection-pool.max-total` | `200` | 最大空闲连接数 | 最大总连接数 |
| `connection-pool.max-per-route` | `50` | — | 每路由最大连接数 |
| `connection-pool.time-to-live` | `900000` | 空闲连接保留时间 | 连接最大存活时间 |
| `connection-pool.connection-request-timeout` | `5000` | — | 从连接池获取连接的等待时间 |
| `connection-pool.evict-idle-connections` | `60000` | — | 触发清理的空闲时间 |

### TraceId 与调用日志

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `enable-trace-id-propagation` | `true`，开启 | 为框架创建的 RestTemplate 添加 TraceId 拦截器 |
| `enable-request-logging` | `true`，开启 | 为框架创建的 RestTemplate 添加出站日志拦截器 |
| `request-logging.max-response-body-length` | `2048` | 响应日志字符数上限，非正值表示完整文本 |

设置 enabled=false 可关闭框架远程调用的自动配置。需要关闭出站日志时，设置 enable-request-logging=false。

## 使用示例

```java
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

/**
 * 使用框架远程客户端的示例服务。
 */
@Service
public class RemoteService {

    private final RestTemplate restTemplate;

    /**
     * 注入应用容器中的 RestTemplate。
     *
     * @param restTemplate 远程客户端
     */
    public RemoteService(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    /**
     * 读取示例远程资源。
     *
     * @return 远程响应文本
     */
    public String query() {
        return restTemplate.getForObject("https://api.example.com/data", String.class);
    }

}
```

POST、请求头和泛型响应可以使用 RestTemplate 的 `postForObject`、`exchange` 等 API。

## 客户端选择

```yaml
solo:
  framework:
    web:
      remote:
        type: HTTP_CLIENT
```

`type` 支持 `OK_HTTP` 和 `HTTP_CLIENT`，相应客户端类在 classpath 中时装配。Web 模块声明了两种客户端库，应用通过依赖裁剪时需保留所选实现。

## TraceId 与日志

框架创建的 RestTemplate 按以下顺序组合拦截器。

1. 应用提供的 ClientHttpRequestInterceptor Bean，按列表注入。
2. 可配置的 TraceId 透传拦截器。
3. 可配置的请求日志拦截器。

TraceId 写入 `X-Request-Id`，规则见 [用户与链路上下文](trace-user.md)。日志记录 URL、方法、自定义请求头、JSON 或表单文本、响应文本和耗时，缓存响应正文以供业务继续读取。

请求日志拦截器捕获到的执行或日志异常转换为错误码 `-7` 的 IErrorException。标准 RestTemplate 响应处理及业务解析继续按客户端 API 执行。

出站文本的记录使用 `enable-request-logging` 和 `request-logging.max-response-body-length` 配置。应用可通过自定义拦截器和协议模型处理出站业务字段的日志规则。

## 扩展方式

### 客户端与请求工厂

| 应用提供的 Bean | 使用说明 |
| --- | --- |
| `RestTemplate` | 完整远程调用配置 |
| `ClientHttpRequestFactory` | 底层请求工厂 |
| `OkHttpClient` / `CloseableHttpClient` | 对应 HTTP 客户端 |
| `ConnectionPool` / `PoolingHttpClientConnectionManager` | 对应连接池 |

### 自定义拦截器

| 应用提供的 Bean | 使用说明 |
| --- | --- |
| `ClientHttpRequestInterceptor` Bean | 框架 RestTemplate 的自定义拦截器列表 |

应用可以声明拦截器 Bean，为框架创建的 RestTemplate 添加公共请求头。

```java
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.ClientHttpRequestInterceptor;

/**
 * 应用远程请求头配置。
 */
@Configuration
public class RemoteHeaderConfiguration {

    /**
     * 为出站请求添加应用标识。
     *
     * @return 公共请求头拦截器
     */
    @Bean
    public ClientHttpRequestInterceptor applicationHeaderInterceptor() {
        return (request, body, execution) -> {
            request.getHeaders().set("X-Application", "example-app");
            return execution.execute(request, body);
        };
    }

}
```

自定义 RestTemplate 由应用自行配置所需拦截器和生命周期。

[Web 模块](../modules/web.md) · [功能导航](../features.md) · [快速开始](../quick-start.md) · [返回主文档](../../README.md)
