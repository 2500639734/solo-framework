# 模块总览

先按应用需要选择 Starter，再按对应文档配置连接和业务代码。每个模块文档都包含依赖、接入步骤、使用示例及配置默认值。

## 模块划分

### 基础模块

| 模块 | 直接依赖 | 接入条件 | 使用文档 |
| --- | --- | --- | --- |
| common | — | 通用工具按需调用 | [通用基础工具](modules/common.md) |
| core | common | Spring Boot 应用及框架根配置 | [核心配置与上下文](modules/core.md) |

### 应用集成模块

| 模块 | 直接依赖 | 接入条件 | 使用文档 |
| --- | --- | --- | --- |
| web | core | Spring MVC 应用 | [Web 开发](modules/web.md) |
| mts | core | 应用数据源配置 | [数据访问](modules/mts.md) |
| redis | core | 应用提供 `RedissonClient` | [Redis 基础能力](modules/redis.md) |

### 功能扩展模块

| 模块 | 直接依赖 | 接入条件 | 使用文档 |
| --- | --- | --- | --- |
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

引入模块后，Maven 会同时引入它依赖的框架模块。例如只添加 crypto，就会同时得到 web、core 和 common。

## 按需组合

### 基础应用

| 功能 | 引入模块 |
| --- | --- |
| 通用对象、集合或编码工具 | common |
| Web API | web |

### 数据库与缓存

| 功能 | 引入模块 |
| --- | --- |
| Web API 与数据库 | web、mts |
| Web API 与 Redis 缓存 | web、redis |

### 并发与接口扩展

| 功能 | 引入模块 |
| --- | --- |
| 数据写入需要分布式锁及事务 | web、mts、lock |
| 方法需要注解限流 | rate-limiter |
| 接口需要请求解密或响应加密 | crypto |

web 传递引入 core、common。锁模块传递引入 redis。客户端连接、业务数据处理，以及客户端的创建和关闭由应用管理。

Excel 位于 web，Protostuff 位于 common。相关第三方库为 optional 依赖，使用对应工具时按模块文档添加。

单独组合 core、mts、redis 或 lock 启动 Spring Boot 应用时，按照 [core 模块](modules/core.md)注册框架根配置。web 已包含该配置入口。

## 统一版本

在应用 POM 中定义版本属性，再为各 Starter 使用同一版本。

```xml
<properties>
    <solo-framework.version>1.0.0</solo-framework.version>
</properties>
```

各模块文档的依赖示例均使用 `${solo-framework.version}`。完整应用 POM 见 [快速开始](quick-start.md)。

## 默认启用情况

### 工具与上下文

| 功能 | 默认行为 | 启用条件 |
| --- | --- | --- |
| common 工具 | 调用方法时执行 | 按方法传入参数，Protostuff 另加依赖 |
| core | 自动登记容器与运行信息，线程池通过 Java 配置注册 | 非 Web 应用注册根配置 |

### Web 功能

| 功能 | 默认行为 | 启用条件 |
| --- | --- | --- |
| Web 接口文档、响应、用户、TraceId、远程调用 | 默认开启 | 按业务需要配置或提供自定义 Bean |
| 请求日志 | 默认开启，包含经过过滤的请求正文 | 通过 request-logging 配置总开关、长度限制及排除规则 |
| 国际化 | 默认关闭 | internation.enabled=true，准备消息资源 |

### 数据库与缓存功能

| 功能 | 默认行为 | 启用条件 |
| --- | --- | --- |
| mts 审计、分页、乐观锁、逻辑删除 | 默认启用相应配置 | 数据库连接、实体及表字段 |
| mts SQL 执行日志和查询限行 | 默认关闭 | 分别设置 sql-execution-log.enabled 和 sql-security.enabled |
| redis | 开关默认开启，检测到客户端后创建 RedisUtils | RedissonClient |

### 功能扩展

| 功能 | 默认行为 | 启用条件 |
| --- | --- | --- |
| lock | 开关默认开启，检测到所需 Bean 后创建模板 | RedissonClient 和 PlatformTransactionManager |
| rate-limiter | 开关默认开启，按方法注解执行限流 | RedissonClient、方法注解和代理调用 |
| crypto | 开关默认开启，按接口注解处理 | HttpCryptoProvider 和接口注解 |

完整配置以各模块文档为准。配置前缀为 `solo.framework`，示例中的 `app.*` 是应用自行定义的配置。

[快速开始](quick-start.md) · [功能导航](features.md) · [测试验证结果](testing.md) · [返回主文档](../README.md)
