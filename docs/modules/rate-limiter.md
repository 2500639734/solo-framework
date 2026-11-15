# 注解限流

> 在方法上使用 RateLimiter 注解，通过 Redis 控制调用频率。

---

## 引入依赖

```xml
<dependency>
    <groupId>com.solo.framework</groupId>
    <artifactId>solo-framework-starter-rate-limiter</artifactId>
    <version>${solo-framework.version}</version>
</dependency>
```

## 功能说明

rate-limiter 依赖 redis 和 web。应用提供 `RedissonClient` 后自动注册 `RateLimiterAspect`，通过 Spring 代理调用被 `@RateLimiter` 标注的方法时执行限流。

## 默认配置

```yaml
solo:
  framework:
    rate-limiter:
      enabled: true
```

设置 `enabled=false` 关闭切面自动装配，应用提供同类型 `RateLimiterAspect` Bean 时使用应用实例。Redis 连接配置见 [redis 模块](redis.md)。

## 使用示例

```java
import com.solo.framework.ratelimiter.annotation.RateLimiter;
import org.springframework.stereotype.Service;

/**
 * 按资源标识限制查询频率的示例服务。
 */
@Service
public class ResourceService {

    /**
     * 返回资源标识，每个资源每分钟最多调用十次。
     *
     * @param resourceId 资源标识
     * @return 资源标识
     */
    @RateLimiter(key = "'example:resource:' + #p0", count = 10, interval = 60)
    public String query(String resourceId) {
        return resourceId;
    }

}
```

## 注解参数

| 参数 | 默认值 | 说明 |
|------|--------|------|
| `key` | 必填 | 固定键或基于方法参数的受信 SpEL |
| `count` | `100` | 每个窗口允许的请求数 |
| `interval` | `60` | 窗口秒数 |
| `type` | `RateType.OVERALL` | 全局或单客户端实例限流 |
| `code` | `-2` | 触发限流后的业务错误码 |
| `message` | `请求过于频繁，请稍后重试` | 公开错误提示 |

切面从实际目标方法解析注解及参数表达式，键为空或空白时拒绝执行。取得令牌后调用原方法，限流失败抛出 `IErrorException`，由 Web 异常处理器转换为统一响应。

## 使用约定

表达式来自应用代码或受信配置。窗口和配额需要为正数。同一个 Redis 限流键使用首次初始化时的配置。不同资源和用途使用明确的键前缀。

调用通过 Spring 代理进入切面，同类内部直接调用沿用 Spring AOP 的代理语义。在业务方法中也可以直接调用 [RedisUtils.rateLimiter](redis.md)。


---

## 相关文档

- [快速开始](../quick-start.md)
- [模块总览](../modules.md)
- [功能导航](../features.md)
- [返回主文档](../../README.md)
