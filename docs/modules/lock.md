# 分布式锁与事务

> 使用 LockTransactionTemplate 在分布式锁内执行事务，事务结束后释放锁。

---

## 引入依赖

```xml
<dependency>
    <groupId>com.solo.framework</groupId>
    <artifactId>solo-framework-starter-lock</artifactId>
    <version>${solo-framework.version}</version>
</dependency>
```

## 功能说明

lock 依赖 redis，应用提供 `RedissonClient` 和 `PlatformTransactionManager` 后，自动配置创建 `LockTransactionTemplate`。应用提供同类型 Bean 时使用应用实例。

## 默认配置

```yaml
solo:
  framework:
    lock:
      enabled: true
      wait-time: 1
      time-unit: SECONDS
```

单锁入口使用默认等待策略，等待时间零表示立即尝试，默认配置要求非负。连接和 Codec 见 [redis 模块](redis.md)，事务管理器按应用数据源配置。

## 使用示例

以下为服务方法内的使用片段，`transactions` 为注入的模板，`updateResource` 为应用业务方法。

```java
// 取得锁后执行 REQUIRED 事务，回调结果直接返回。
Result result = transactions.execute(
        "example:resource:" + resourceId,
        status -> updateResource(resourceId));
```

多锁重载可显式设置每把锁的等待时间和竞争失败异常。

```java
Result result = transactions.execute(
        Arrays.asList("example:resource:a", "example:resource:b"),
        2,
        TimeUnit.SECONDS,
        () -> new IllegalStateException("资源正在处理中"),
        status -> updateResources());
```

## 锁与事务边界

1. 锁键去重后按字典序获取，降低多资源调用间的锁顺序冲突。
2. 全部锁取得后执行 Spring REQUIRED 事务。
3. 新建事务在提交或回滚后释放锁。
4. 参与已有外层事务时，锁保留到外层事务真正结束。
5. 释放锁按获取顺序逆序执行。

锁通过客户端看门狗续期。回调抛出的运行时异常沿用 TransactionTemplate 的回滚语义，回调也可通过 `status.setRollbackOnly()` 标记回滚。

## 失败处理

| 场景 | 行为 |
|------|------|
| 某把锁竞争失败 | 使用指定异常工厂，释放已经取得的锁 |
| 等待期间中断 | 恢复线程中断标记，抛出 IllegalStateException |
| 业务执行失败 | 原异常继续传播，事务完成后清理锁 |
| 单把锁释放失败 | 记录异常类型，继续释放其他已取得的锁 |

模板复用应用的客户端和事务管理器。配置开关决定是否自动创建模板，锁键和事务中的业务操作由调用方传入。


---

## 相关文档

- [快速开始](../quick-start.md)
- [模块总览](../modules.md)
- [功能导航](../features.md)
- [返回主文档](../../README.md)
