# Solo Framework

Solo Framework 是一款用于快速构建 Spring Boot 应用程序的框架，简化了 Web 开发中的常用配置，并针对常用中间件提供统一的接入方式，让使用者可以更专注于业务逻辑。

## Solo Framework 设计理念

### 为什么需要 Solo Framework

随着云原生架构的普及，Kubernetes 等基础设施已逐步接管了 Spring Cloud 所解决的服务治理与运维问题。在这种背景下，开发者基于 Spring Boot 就可以快速构建应用。

尽管 Spring Boot 已经简化了大量配置，实际开发中仍有一些重复工作需要处理。

- **API 文档集成**。集成 Swagger、Knife4j，并处理文档扫描、页面信息等配置。
- **统一响应规范**。定义接口返回结构、业务错误码和全局异常处理方式。
- **参数校验**。处理分组校验、集合参数、枚举值和校验错误提示。
- **JSON 返回规范**。统一日期格式、空字段处理和字段脱敏规则。
- **MyBatis-Plus 配置**。整合数据源、分页、逻辑删除、乐观锁和审计字段填充。
- **日志与上下文**。在请求中设置用户信息和 TraceId，记录调用日志，并在请求结束后清理。

### 核心理念

Solo Framework 将这些常用配置和处理方式封装为 Spring Boot Starter。使用者引入需要的模块，完成少量配置后，就可以开始编写业务代码。

框架也保留了自定义配置和实现的方式，例如使用应用自己的用户解析器、Redis 客户端、事务管理器和加解密协议。

### 与其它开发平台的差异

常见的快速开发平台集成了 CRUD、权限管理、代码生成器、流程引擎、定时任务等功能，通常以完整项目的方式交付。

Solo Framework 采用标准的 Spring Boot Starter 接入方式。

| 项目 | 快速开发平台 | Solo Framework |
|------|--------------|----------------|
| 接入方式 | 下载项目模板，在模板上继续开发 | 在应用中引入 Starter 依赖 |
| 项目结构 | 沿用平台的项目结构 | 使用应用自己的包结构和业务模型 |
| 功能选择 | 根据平台提供的模块进行调整 | 按需要组合 Starter |
| 升级方式 | 合并平台代码或迁移项目 | 更新对应依赖版本 |

## Solo Framework 架构图

### 框架架构

虚线框表示框架边界，矩形框表示 Starter 模块，模块内部列出主要能力。实线箭头表示必需的模块依赖，虚线箭头表示可选接入或适配，方向由使用方指向被依赖方。模块全名为 `solo-framework-starter-xxx`。

[![Solo Framework 架构，展示八个模块的功能边界和依赖关系](solo-framework.png)](solo-framework.png)

引入一个 Starter 时，Maven 会传递引入它依赖的模块。例如 `crypto` 会引入 `web → core → common`，`rate-limiter` 会同时引入 `web` 与 `redis` 及其基础依赖。`web → mts` 的虚线表示可选的分页响应适配，应用同时引入 mts 后，Web 可将 MyBatis-Plus 的 Page 转换为 PageResponse。

### 按需引入

下表列出应用 POM 中直接声明的模块，传递依赖由 Maven 引入。各模块统一使用 `com.solo.framework` groupId 和相同版本。

#### 基础工具与上下文

| 功能 | 引入模块 | 接入说明 |
| --- | --- | --- |
| 通用工具 | `common` | [按需调用工具方法](docs/modules/common.md) |
| 配置、上下文与线程池工具 | `core` | [单独使用时注册框架根配置，线程池通过 Java 配置注册](docs/modules/core.md) |

#### Web 接口

| 功能 | 引入模块 | 接入说明 |
| --- | --- | --- |
| Web API | `web` | [Spring MVC 应用，包含根配置入口](docs/modules/web.md) |
| HTTP 请求解密与响应加密 | `crypto` | [应用提供 HttpCryptoProvider，通过接口注解启用](docs/modules/crypto.md) |

#### 数据库与缓存

| 功能 | 引入模块 | 接入说明 |
| --- | --- | --- |
| Web API 与数据库 | `web`、`mts` | [提供数据源连接配置，可复用已有 DataSource](docs/modules/mts.md) |
| Web API 与 Redis 缓存 | `web`、`redis` | [应用提供 RedissonClient](docs/modules/redis.md) |

#### 并发控制

| 功能 | 引入模块 | 接入说明 |
| --- | --- | --- |
| 分布式锁内执行事务 | `lock` | [应用提供 RedissonClient 与 PlatformTransactionManager](docs/modules/lock.md) |
| 方法注解限流 | `rate-limiter` | [应用提供 RedissonClient，通过 Spring 代理调用方法](docs/modules/rate-limiter.md) |

`mts`、`redis`、`lock` 的非 Web 组合接入方式见 [core 根配置注册](docs/modules/core.md#配置接入)。Excel 和 Protostuff 工具所需的可选依赖见对应模块文档。

## 框架模块说明

### 基础模块

| 模块 | 功能 | 使用文档 |
| --- | --- | --- |
| `solo-framework-starter-common` | 常用工具库、对象复制、集合处理、日志、时间、AES-GCM 和 Protostuff | [通用基础工具](docs/modules/common.md) |
| `solo-framework-starter-core` | 框架配置、运行时上下文、环境查询、表达式和线程池工具 | [核心配置与上下文](docs/modules/core.md) |

### 应用集成模块

| 模块 | 功能 | 使用文档 |
| --- | --- | --- |
| `solo-framework-starter-web` | Swagger/Knife4j、FastJSON2、统一响应、异常处理、参数校验、请求日志、TraceId、国际化、远程调用和 Excel | [Web 开发](docs/modules/web.md) |
| `solo-framework-starter-mts` | MyBatis-Plus、数据源、分页、审计字段、乐观锁、逻辑删除、SQL 日志和查询限行 | [数据访问](docs/modules/mts.md) |
| `solo-framework-starter-redis` | Redis 缓存、集合、消息、计数、GEO、有序集合和程序化限流 | [Redis 基础功能](docs/modules/redis.md) |

### 功能扩展模块

| 模块 | 功能 | 使用文档 |
| --- | --- | --- |
| `solo-framework-starter-lock` | 分布式锁与事务模板，事务结束后释放锁 | [分布式锁与事务](docs/modules/lock.md) |
| `solo-framework-starter-rate-limiter` | 通过方法注解配置 Redis 限流 | [注解限流](docs/modules/rate-limiter.md) |
| `solo-framework-starter-crypto` | HTTP 请求自动解密、响应自动加密和协议自定义 | [HTTP 自动加解密](docs/modules/crypto.md) |

模块依赖和组合方式见[模块总览](docs/modules.md)。各模块的配置和使用示例分别放在对应文档中。

## Solo Framework 应用案例

基于 Solo Framework + DeepSeek，仅需一天就能快速开发小程序所需的后端接口。

扫码体验轻点记账小程序。

![轻点记账小程序](tapBill.png)

## 快速开始

从引入依赖、配置应用到编写第一个接口，见[快速开始](docs/quick-start.md)。

需要查询某项功能的配置时，可以从[功能导航](docs/features.md)进入对应文档。各模块的测试场景和覆盖率见[测试验证结果](docs/testing.md)。

## 版本信息

| 项目 | 版本 |
|------|------|
| Solo Framework | `1.0.0` |
| Java | `8` |
| Spring Boot | `2.5.7` |
| Maven | `3.6.0` |

## 版本更新日志

### v1.0.1

- 新增 Redis 缓存、分布式锁与事务、方法注解限流、HTTP 自动加解密模块。
- 新增对象复制、集合处理、时间与百分数计算、AES-GCM、Protostuff 和 Excel 工具。
- 新增线程池上下文传播、字段脱敏、SQL 执行日志和查询结果限行。
- 优化请求日志，支持 Filter 模式、正文记录、字段排除及敏感信息过滤。
- 优化审计字段更新和枚举校验。
- 修复国际化默认关闭时仍注册组件、关闭 Swagger 后 Knife4j 页面仍可访问的问题。
- 完善模块接入文档、架构图和自动化测试。

### v1.0.0

- 提供 common、core、web、mts 基础 Starter 和统一配置。
- 集成 Swagger / Knife4j、FastJSON2、统一响应、异常处理、参数校验和国际化。
- 提供用户上下文、TraceId 透传、请求日志及 RestTemplate 远程调用。
- 集成 MyBatis-Plus 数据源、分页查询、审计字段、乐观锁和逻辑删除。

## 开源协议

本项目基于 Apache License 2.0 开源协议。

## 参与项目

欢迎提交 Issue 和 Pull Request，共同完善 Solo Framework。
