# 模块总览

> 查看各模块的功能、依赖和使用条件，按项目需要引入。

---

## 模块划分

| 模块 | 直接依赖的框架模块 | 接入条件 | 模块文档 |
|------|--------------------|----------|----------|
| common | — | 通用工具按需调用 | [通用基础工具](modules/common.md) |
| core | common | Spring Boot 应用及框架根配置 | [核心配置与上下文](modules/core.md) |
| web | core | Spring MVC 应用 | [Web 开发](modules/web.md) |
| mts | core | 应用数据源配置 | [数据访问](modules/mts.md) |
| redis | core | 应用提供 `RedissonClient` | [Redis 基础能力](modules/redis.md) |
| lock | redis | 应用提供 `RedissonClient` 和 `PlatformTransactionManager` | [分布式锁与事务](modules/lock.md) |
| rate-limiter | redis、web | 应用提供 `RedissonClient`，通过 Spring 代理调用方法 | [注解限流](modules/rate-limiter.md) |
| crypto | web | 应用提供 `HttpCryptoProvider`，通过注解选择接口 | [HTTP 自动加解密](modules/crypto.md) |

完整的 Maven 模块名为 `solo-framework-starter-xxx`，groupId 统一为 `com.solo.framework`。父工程 `solo-framework-parent` 管理依赖版本和构建配置。

## 依赖关系

```text
common
└── core
    ├── web
    │   ├── crypto
    │   └── rate-limiter ← redis
    ├── mts
    └── redis
        └── lock
```

上表和依赖图列出模块运行所需的依赖。各模块的测试依赖在对应 POM 中单独声明。

## 按需组合

| 应用场景 | 引入模块 |
|----------|----------|
| 通用对象、集合或编码工具 | common |
| Web API | web |
| Web API 与数据库 | web、mts |
| Web API 与 Redis 缓存 | web、redis |
| 数据写入需要分布式锁及事务 | web、mts、lock |
| 方法需要注解限流 | rate-limiter |
| 接口需要请求解密或响应加密 | crypto |

web 传递引入 core、common。锁模块传递引入 redis。客户端连接、业务数据处理，以及客户端的创建和关闭由应用管理。

Excel 位于 web，Protostuff 位于 common。相关第三方库为 optional 依赖，使用对应工具时按模块文档显式声明。

单独组合 core、mts、redis 或 lock 启动 Spring Boot 应用时，按照 [core 模块](modules/core.md)注册框架根配置。web 已包含该配置入口。

## 统一版本

在应用 POM 中定义版本属性，再为各 Starter 使用同一版本。

```xml
<properties>
    <solo-framework.version>1.0.0</solo-framework.version>
</properties>
```

各模块文档的依赖示例均使用 `${solo-framework.version}`。完整应用 POM 见 [快速开始](quick-start.md)。

## 配置与扩展

各模块的开关放在对应的 `solo.framework` 配置下。模块文档中列出了默认值、需要提供的 Bean 和自定义方式。手动创建工具对象时，使用构造方法或调用方法中传入的参数。

## 相关文档

- [快速开始](quick-start.md)
- [功能导航](features.md)
- [测试与覆盖率](testing.md)
- [返回主文档](../README.md)
