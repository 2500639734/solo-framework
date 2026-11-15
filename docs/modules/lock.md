# 分布式锁与事务

`solo-framework-starter-lock` 提供 LockTransactionTemplate，用于在分布式锁内执行数据库事务。模板取得全部锁后开始事务，在事务提交或回滚后释放锁。

## 引入依赖

```xml
<dependency>
    <groupId>com.solo.framework</groupId>
    <artifactId>solo-framework-starter-lock</artifactId>
    <version>${solo-framework.version}</version>
</dependency>
```

该模块会传递引入 `redis`、`core` 和 `common`。使用框架数据访问能力时再添加 `mts`，提供 Web API 时再添加 `web`。

## 配置 Redis 与事务管理器

启动应用前，需要准备以下 Bean。

| 功能 | 所需 Bean | 配置说明 |
| --- | --- | --- |
| 获取分布式锁 | `RedissonClient` | 参考 [Redis 连接配置](redis.md#配置-redis-连接) |
| 执行数据库事务 | `PlatformTransactionManager` | 使用应用已有的 Spring 事务管理器，或由数据源自动配置提供 |

使用 mts 的应用按[数据源配置](mts.md#配置数据源)填写连接信息。下例中的事务管理器和 JdbcTemplate 应使用同一个 DataSource。

单独在非 Web 应用中使用 lock 时，完成 [core 配置接入](core.md#配置接入)。

## 在锁内更新数据

以下示例扣减库存。先在业务数据库中创建表。

```sql
CREATE TABLE inventory (
    id BIGINT PRIMARY KEY,
    stock INT NOT NULL
);
INSERT INTO inventory (id, stock) VALUES (1, 100);
```

将库存服务注册到 Spring。

```java
import com.solo.framework.lock.LockTransactionTemplate;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 库存扣减服务。
 */
@Service
public class InventoryService {

    private final LockTransactionTemplate transactions;
    private final JdbcTemplate jdbc;

    /**
     * 注入锁事务模板及业务数据源。
     *
     * @param transactions 锁事务模板
     * @param dataSource 业务数据源
     */
    public InventoryService(LockTransactionTemplate transactions, DataSource dataSource) {
        this.transactions = transactions;
        this.jdbc = new JdbcTemplate(dataSource);
    }

    /**
     * 在商品锁内扣减库存，库存不足时回滚。
     *
     * @param itemId 商品标识
     * @param quantity 扣减数量，必须大于零
     */
    public void decrease(long itemId, int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("扣减数量必须大于零");
        }
        transactions.execute("inventory:" + itemId, status -> {
            int changed = jdbc.update(
                    "UPDATE inventory SET stock = stock - ? WHERE id = ? AND stock >= ?",
                    quantity, itemId, quantity);
            if (changed != 1) {
                throw new IllegalStateException("库存不足");
            }
            return null;
        });
    }

}
```

调用 `decrease(1, 2)` 时，模板先获取 `inventory:1`，再执行 REQUIRED 事务。扣减成功后提交，运行时异常触发回滚，事务结束后释放锁。

## 配置项与默认行为

前缀为 `solo.framework.lock`。

```yaml
solo:
  framework:
    lock:
      enabled: true
      wait-time: 1
      time-unit: SECONDS
```

| 配置项 | 默认值 | 说明 |
|--------|--------|------|
| `enabled` | `true`，开启 | RedissonClient 和 PlatformTransactionManager 都存在时自动创建模板 |
| `wait-time` | `1` | 单锁入口获取锁的最长等待时间，必须大于等于零 |
| `time-unit` | `SECONDS` | 等待时间单位，支持 TimeUnit 枚举值 |

`wait-time=0` 表示立即尝试获取锁。锁持有期间由 Redisson 看门狗续期。应用提供 LockTransactionTemplate Bean 时使用应用实例，`enabled=false` 可关闭模板的自动创建。

## 同时锁定多个资源

多锁重载可为单次操作指定等待时间和竞争失败异常。下面的 `transactions` 为注入的模板，`updateResources()` 为应用更新资源的方法。

```java
Result result = transactions.execute(
        Arrays.asList("resource:1", "resource:2"),
        2,
        TimeUnit.SECONDS,
        () -> new IllegalStateException("资源正在处理中"),
        status -> updateResources());
```

锁键会先去重，再按字典序逐个获取，释放时使用相反顺序。等待时间针对每把锁。

## 与外层事务一起使用

模板使用 Spring REQUIRED 事务传播。如果调用前已经存在事务，模板会参与外层事务，锁一直保留到外层事务真正提交或回滚。

回调可以通过 `status.setRollbackOnly()` 标记回滚。业务异常会继续传递给调用方。

| 场景 | 处理说明 |
|------|----------|
| 某把锁获取失败 | 释放已经取得的锁，抛出调用方指定的异常 |
| 等待锁时线程中断 | 恢复中断标记，抛出 IllegalStateException |
| 回调抛出运行时异常 | 按 Spring 事务规则回滚，事务结束后释放锁 |
| 单把锁释放失败 | 记录异常类型，继续释放其他已取得的锁 |

[Redis 缓存](redis.md) · [数据访问](mts.md) · [返回首页](../../README.md)
