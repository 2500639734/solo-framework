# Redis 基础能力

> 通过应用的 RedissonClient 操作缓存、集合、消息和计数，并支持程序化限流。

---

## 引入依赖

```xml
<dependency>
    <groupId>com.solo.framework</groupId>
    <artifactId>solo-framework-starter-redis</artifactId>
    <version>${solo-framework.version}</version>
</dependency>
```

## 功能说明

redis 依赖 core，使用 Redisson `3.17.7`。应用提供 `RedissonClient` 后，自动配置创建可注入的 `RedisUtils`。

| 能力 | 主要方法 |
|------|----------|
| 对象缓存 | `setCacheObject`、`getCacheObject`、`deleteObject`、`isExistsObject` |
| 条件写入 | `setObjectIfAbsent`、`setObjectIfExists` |
| 过期时间 | Duration 写入、`setCacheObjectAt`、`expire`、`getTimeToLive` |
| List / Set | 批量写入、追加、完整读取、List 范围读取 |
| Map | 单字段及多字段读写、字段集合、批量删除 |
| 原子计数 | `setAtomicValue`、`getAtomicValue`、`incrAtomicValue`、`decrAtomicValue` |
| 发布订阅 | `publish`、`subscribe` |
| 键扫描 | `keys`、`deleteKeys`、`hasKey` |
| GEO | `batchDeleteGeo` |
| 有序集合 | 成员及分数、范围、排名、计数、过期和同步或异步删除 |
| 程序化限流 | `rateLimiter` |

`RedisUtils.getClient()` 返回应用提供的客户端，供需要原生 Redisson 能力的场景使用。

## 默认配置

```yaml
solo:
  framework:
    redis:
      enabled: true
```

该开关控制 RedisUtils 的自动装配。应用提供自己的 `RedisUtils` Bean 时，自动配置使用应用实例。连接地址、认证、拓扑、Codec 和客户端关闭由应用管理。

下面展示单节点客户端配置，连接参数从应用环境读取。

```java
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * 应用的 Redis 客户端配置。
 */
@Configuration
public class RedisConfiguration {

    /**
     * 创建由 Spring 管理的 Redisson 客户端。
     *
     * @param environment 应用环境
     * @return Redis 客户端
     */
    @Bean(destroyMethod = "shutdown")
    public RedissonClient redissonClient(Environment environment) {
        Config config = new Config();
        config.useSingleServer()
                .setAddress(environment.getRequiredProperty("app.redis.address"));

        // 配置了密码时再启用客户端认证。
        String password = environment.getProperty("app.redis.password");
        if (password != null && ! password.isEmpty()) {
            config.useSingleServer().setPassword(password);
        }

        return Redisson.create(config);
    }

}
```

```yaml
app:
  redis:
    address: redis://127.0.0.1:6379
    password: ${REDIS_PASSWORD:}
```

其中 `app.redis` 属于示例应用配置。已有 Redisson Starter 或客户端配置的应用可以直接复用对应 Bean。非 Web 应用的根属性注册见 [core 模块](core.md)。

## 对象与 TTL

以下片段中的 `redis` 为注入的 RedisUtils。

```java
redis.setCacheObject("example:item:1", "value", Duration.ofMinutes(5));
String value = redis.getCacheObject("example:item:1");
boolean created = redis.setObjectIfAbsent(
        "example:item:2", "value", Duration.ofSeconds(30));
boolean updated = redis.setObjectIfExists(
        "example:item:2", "changed", Duration.ofSeconds(30));

// 原子写入并按 Unix 秒级绝对时间过期。
redis.setCacheObjectAt("example:item:3", "value", Instant.now().plusSeconds(60).getEpochSecond());
```

Duration 对象写入及条件写入使用毫秒精度，TTL 至少一毫秒。`getTimeToLive` 返回 Redis 毫秒剩余寿命值。保留旧 TTL 的 `setCacheObject(key, value, true)` 使用 Redis 6 及以上的原生命令。绝对过期写入通过原子批次同时提交值与过期时间。

## 集合与消息

```java
redis.setCacheList("example:list", Arrays.asList("a", "b"));
List<String> values = redis.getCacheListRange("example:list", 0, 1);
redis.setCacheMapValue("example:map", "field", "value");
redis.zSetAdd("example:sorted", 10, "member");
List<Double> scores = redis.getZSetMemberScores(
        "example:sorted", Arrays.asList("member", "missing"));

redis.subscribe("example:events", String.class, message -> handleMessage(message));
redis.publish("example:events", "changed");
```

有序集合范围下标包含首尾位置，排名从零开始，批量分数结果与输入顺序一致，缺少成员的位置为空。异步写入和删除由客户端提交，调用方在需要时协调完成时机。

键扫描重载的 `limit` 为正数时限制收集数量，非正值表示不限数量。键监听器沿用 Redisson 的原生能力，Redis 的键空间事件配置由应用按监听类型启用。

## 程序化限流

```java
long available = redis.rateLimiter("example:quota", RateType.OVERALL, 10, 60);
```

配额和窗口秒数均需要大于零。成功返回可用令牌数，失败返回 `-1`。首次调用确定该键的 Redisson 限流配置，后续配额调整及生命周期通过客户端公共 API 管理。方法注解方式见 [注解限流模块](rate-limiter.md)。


---

## 相关文档

- [快速开始](../quick-start.md)
- [模块总览](../modules.md)
- [功能导航](../features.md)
- [返回主文档](../../README.md)
