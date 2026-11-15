# Redis 缓存

`solo-framework-starter-redis` 基于 Redisson，提供对象缓存、集合、计数、发布订阅、有序集合和程序化限流。业务中注入 `RedisUtils` 即可使用。

## 引入依赖

```xml
<dependency>
    <groupId>com.solo.framework</groupId>
    <artifactId>solo-framework-starter-redis</artifactId>
    <version>${solo-framework.version}</version>
</dependency>
```

模块使用 Redisson 3.17.7，传递引入 `core` 和 `common`。Web 应用同时引入 `web`。非 Web 应用先完成 [core 配置接入](core.md#配置接入)。

## 配置 Redis 连接

在 `application.yml` 中填写 Redis 地址。

```yaml
app:
  redis:
    address: redis://127.0.0.1:6379
    password: ${REDIS_PASSWORD:}

solo:
  framework:
    redis:
      enabled: true
```

`app.redis` 是下面配置类读取的应用配置。已经使用 Redisson Starter 的应用可直接复用已有的 `RedissonClient`。

```java
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * Redis 客户端配置。
 */
@Configuration
public class RedisConfiguration {

    /**
     * 创建随应用关闭的 Redis 客户端。
     *
     * @param environment 应用配置
     * @return Redis 客户端
     */
    @Bean(destroyMethod = "shutdown")
    public RedissonClient redissonClient(Environment environment) {
        Config config = new Config();
        config.useSingleServer()
                .setAddress(environment.getRequiredProperty("app.redis.address"));
        String password = environment.getProperty("app.redis.password");
        if (password != null && !password.isEmpty()) {
            config.useSingleServer().setPassword(password);
        }
        return Redisson.create(config);
    }

}
```

框架检测到 `RedissonClient` 后自动创建 `RedisUtils`。连接方式、集群拓扑和 Codec 使用该客户端的设置。

## 写入和读取缓存

```java
import com.solo.framework.redis.util.RedisUtils;
import java.time.Duration;
import org.springframework.stereotype.Service;

/**
 * 用户昵称缓存。
 */
@Service
public class UserNameCache {

    private final RedisUtils redis;

    /**
     * 注入缓存工具。
     *
     * @param redis 缓存工具
     */
    public UserNameCache(RedisUtils redis) {
        this.redis = redis;
    }

    /**
     * 缓存昵称，有效期五分钟。
     *
     * @param userId 用户标识
     * @param name 昵称
     */
    public void save(long userId, String name) {
        redis.setCacheObject("user:name:" + userId, name, Duration.ofMinutes(5));
    }

    /**
     * 读取昵称。
     *
     * @param userId 用户标识
     * @return 昵称，缓存不存在时为 null
     */
    public String get(long userId) {
        return redis.getCacheObject("user:name:" + userId);
    }

}
```

## 配置项与默认行为

### 缓存工具开关

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `solo.framework.redis.enabled` | `true`，开启 | 检测到 RedissonClient 时自动创建 RedisUtils |

### 示例连接配置

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `app.redis.address` | 示例中必填 | 上述配置类使用的 Redis 连接地址 |
| `app.redis.password` | 示例中为空 | 上述配置类使用的连接密码 |

设置 `enabled=false` 可关闭 RedisUtils 的自动创建。应用声明自己的 RedisUtils Bean 时，框架使用该实例。Redis 客户端的创建和关闭由应用配置负责。

## 缓存与过期时间

下面的 `redis` 为注入的 RedisUtils。

```java
redis.setCacheObject("item:1", "value");
redis.setCacheObject("item:2", "value", Duration.ofSeconds(30));
redis.setCacheObject("item:2", "changed", true);
redis.setCacheObjectAt("item:3", "value", Instant.now().plusSeconds(60).getEpochSecond());
boolean created = redis.setObjectIfAbsent("item:4", "value", Duration.ofMinutes(1));
boolean updated = redis.setObjectIfExists("item:4", "changed", Duration.ofMinutes(1));
long remainingMillis = redis.getTimeToLive("item:2");
redis.deleteObject("item:1");
```

### 写入与条件更新

| 使用入口 | 使用说明 |
| --- | --- |
| `setCacheObject(key, value)` | 写入值并清除原有过期时间 |
| `setCacheObject(key, value, duration)` | 写入值并设置毫秒精度的有效期，至少一毫秒 |
| `setCacheObject(key, value, true)` | 更新值并保留原过期时间，需要 Redis 6 或以上 |
| `setObjectIfAbsent` | 键不存在时写入，成功返回 true |
| `setObjectIfExists` | 键存在时更新，成功返回 true |

### 过期时间

| 使用入口 | 使用说明 |
| --- | --- |
| `setCacheObjectAt` | 原子写入并设置 Unix 秒级绝对过期时间 |
| `getTimeToLive` | 返回 Redis 的毫秒剩余寿命值，-1 表示永久，-2 表示键不存在 |

## 集合、计数和消息

```java
redis.setCacheList("notice:list", Arrays.asList("a", "b"));
List<String> notices = redis.getCacheListRange("notice:list", 0, 1);
redis.setCacheMapValue("profile:1", "name", "Solo");
redis.zSetAdd("ranking", 10, "user:1");
long views = redis.incrAtomicValue("article:1:views");

redis.subscribe("notice:topic", String.class, message -> handleNotice(message));
redis.publish("notice:topic", "changed");
```

`handleNotice` 为应用收到消息后的处理方法。

### 集合操作

| 功能 | 使用入口 |
| --- | --- |
| List | `setCacheList`、`addCacheList`、`getCacheList`、`getCacheListRange` |
| Set | `setCacheSet`、`addCacheSet`、`getCacheSet` |
| Map | `setCacheMap`、`getCacheMap`、`setCacheMapValue`、`getCacheMapValue`、`getMultiCacheMapValue` |

### 计数与消息

| 功能 | 使用入口 |
| --- | --- |
| 计数 | `setAtomicValue`、`getAtomicValue`、`incrAtomicValue`、`decrAtomicValue` |
| 消息 | `publish`、`subscribe` |

### 有序集合、键和 GEO

| 功能 | 使用入口 |
| --- | --- |
| 有序集合 | `zSetAdd`、`getZSetMembers`、`getZSetMembersReversed`、`getZSetMemberRank`、`getZSetMemberScores` |
| 键扫描 | `keys(pattern)`、`keys(pattern, limit)`、`deleteKeys(pattern)` |
| GEO 删除 | `batchDeleteGeo` |

List 和有序集合的范围包含首尾下标，排名从零开始。批量读取分数时，结果顺序与输入成员一致，缺失成员的位置为空。`setCacheList` 会追加列表元素。

扫描时 `limit` 大于零表示返回条数上限，非正值表示收集全部匹配键。使用键监听器时，需要按 Redisson 监听类型配置 Redis 键空间通知。

## 程序化限流

```java
long remaining = redis.rateLimiter("quota:query", RateType.OVERALL, 10, 60);
```

该调用每次申请一个令牌，每 60 秒最多通过 10 次。成功返回剩余令牌数，申请失败返回 -1。配额和窗口秒数均需大于零。同一个键使用首次初始化时的规则，调整现有键的规则可通过 `redis.getClient().getRateLimiter(key)` 操作。

使用方法注解限流时，接入 [rate-limiter 模块](rate-limiter.md)。原生 Redisson 能力可通过 `redis.getClient()` 调用。

[模块总览](../modules.md) · [快速开始](../quick-start.md) · [返回首页](../../README.md)
