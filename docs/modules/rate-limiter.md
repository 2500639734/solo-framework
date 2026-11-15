# 注解限流

`solo-framework-starter-rate-limiter` 使用 Redis 控制方法调用频率。为方法添加 `@RateLimiter` 后，Spring 代理会先申请令牌，再执行方法。限流键可以根据调用参数生成。

## 引入依赖

```xml
<dependency>
    <groupId>com.solo.framework</groupId>
    <artifactId>solo-framework-starter-rate-limiter</artifactId>
    <version>${solo-framework.version}</version>
</dependency>
```

该模块会传递引入 `web` 和 `redis`。按 [Redis 连接配置](redis.md#配置-redis-连接)提供 RedissonClient 后，框架自动注册限流切面。

## 给业务方法加上限流

下面的服务按资源标识限流，每个资源每分钟最多允许十次调用。

```java
import com.solo.framework.ratelimiter.annotation.RateLimiter;
import org.springframework.stereotype.Service;

/**
 * 按资源维度限制查询频率。
 */
@Service
public class ResourceService {

    /**
     * 查询资源标识。
     *
     * @param resourceId 资源标识
     * @return 资源标识
     */
    @RateLimiter(key = "'resource:query:' + #p0", count = 10, interval = 60)
    public String query(String resourceId) {
        return resourceId;
    }

}
```

Controller 注入服务并调用该方法。

```java
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 资源查询接口。
 */
@RestController
public class ResourceController {

    private final ResourceService resources;

    /**
     * 注入经过 Spring 代理的查询服务。
     *
     * @param resources 查询服务
     */
    public ResourceController(ResourceService resources) {
        this.resources = resources;
    }

    /**
     * 查询指定资源。
     *
     * @param id 资源标识
     * @return 资源标识
     */
    @GetMapping("/resource")
    public String query(@RequestParam("id") String id) {
        return resources.query(id);
    }

}
```

连续访问 `GET /resource?id=1`，前十次调用可以进入业务方法，令牌不足时返回业务码 -2，默认提示为“请求过于频繁，请稍后重试”。响应的 HTTP 状态使用 Web 异常配置，默认是 200。

## 配置项与默认行为

```yaml
solo:
  framework:
    rate-limiter:
      enabled: true
```

| 配置项 | 默认值 | 说明 |
|--------|--------|------|
| `solo.framework.rate-limiter.enabled` | `true`，开启 | RedissonClient 存在时自动注册 RateLimiterAspect |

限流规则由每个方法的注解指定。设置 `enabled=false` 可关闭切面的自动注册，应用提供 RateLimiterAspect Bean 时使用应用实例。

### 注解参数

| 参数 | 默认值 | 说明 |
|------|--------|------|
| `key` | 必填 | Redis 限流键，支持固定文本和 SpEL |
| `count` | `100` | 每个窗口允许申请的令牌数，必须大于零 |
| `interval` | `60` | 窗口秒数，必须大于零 |
| `type` | `RateType.OVERALL` | 同一个键的限流范围，默认所有客户端共享配额 |
| `code` | `-2` | 令牌不足时的业务错误码 |
| `message` | `请求过于频繁，请稍后重试` | 令牌不足时的公开提示 |

`RateType.PER_CLIENT` 按 Redisson 客户端实例分别计算配额。

## 选择限流键

| 功能 | 注解写法 |
| --- | --- |
| 一个方法共用配额 | `key = "report:generate"` |
| 按第一个参数分配配额 | `key = "'resource:query:' + #p0"` |
| 按对象属性分配配额 | `key = "'user:query:' + #p0.userId"` |
| 使用模板拼接 | `key = "resource:#{#p0}"` |

表达式中的 `#p0`、`#p1` 对应方法参数，也可使用 `#a0`、`#a1`。键为空或空白时会抛出 IllegalArgumentException。

为不同用途使用不同的键前缀。同一个键使用首次初始化时的配额和窗口，后续调整该键可通过 Redisson 的 RRateLimiter API 完成。

## 方法调用方式

限流依赖 Spring AOP。将带注解的对象注册为 Spring Bean，并通过注入后的 Bean 调用方法。一个类内部直接调用自身方法时，调用会沿用 Spring AOP 的自调用规则。

需要在普通业务流程中手动申请令牌时，可以使用 [RedisUtils.rateLimiter](redis.md#程序化限流)。

[Redis 缓存](redis.md) · [全局异常处理](../features/exceptions.md) · [返回首页](../../README.md)
