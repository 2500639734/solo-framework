# 功能导航

Web 功能按下表选择，数据库、缓存和工具类见后面的基础与数据能力。

## Web 功能

引入 `solo-framework-starter-web` 后，根据具体功能配置和扩展。

### 接口处理

| 功能 | 使用说明 | 默认行为 |
| --- | --- | --- |
| [接口文档](features/swagger.md) | Swagger UI、Knife4j、扫描范围及页面信息 | 开启 |
| [JSON 与字段脱敏](features/json.md) | FastJSON2、日期格式、空值与字符串脱敏 | 使用默认 JSON 配置，脱敏按注解选择 |
| [统一响应](features/response.md) | `ApiResponse`、字符串响应、分页包装与接口排除 | 开启 |
| [全局异常处理](features/exceptions.md) | 框架错误码、业务异常、HTTP 状态和异常日志 | 装配全局异常处理器 |
| [参数校验](features/validation.md) | 基础约束、分组、集合、枚举和程序化校验 | 按接口及字段约束执行 |

### 上下文与日志

| 功能 | 使用说明 | 默认行为 |
| --- | --- | --- |
| [用户与链路上下文](features/trace-user.md) | 用户解析、TraceId、MDC 和出站透传 | 用户及 TraceId 过滤器开启 |
| [国际化](features/internationalization.md) | 消息资源、语言区域和切换接口 | 默认关闭 |
| [请求日志](features/request-logging.md) | 拦截器或 Filter、正文、副本过滤、异步完成 | 元信息开启，正文关闭 |

### HTTP 与文件

| 功能 | 使用说明 | 默认行为 |
| --- | --- | --- |
| [远程调用](features/remote.md) | RestTemplate、OkHttp、Apache HttpClient、连接池和日志 | 开启，使用 OkHttp |
| [Excel 与 HTTP 工具](features/excel-http.md) | Excel 导入导出、模板复制、Cookie 和响应头 | 按需调用，Excel 添加依赖 |

## 基础与数据能力

### 基础工具与上下文

| 功能 | 使用文档 |
| --- | --- |
| 对象复制、集合转换、日志、反射、百分数和时间 | [common 模块](modules/common.md) |
| AES-GCM、Protostuff 编解码 | [common 模块](modules/common.md) |
| 应用上下文、环境、注解、表达式、异步任务适配 | [core 模块](modules/core.md) |

### 数据库与缓存

| 功能 | 使用文档 |
| --- | --- |
| 数据源、审计字段、乐观锁、逻辑删除、分页和实体复制 | [mts 模块](modules/mts.md) |
| SQL 执行日志和查询结果限行 | [mts 模块](modules/mts.md) |
| Redis 缓存、集合、消息、计数、GEO、有序集合及程序化限流 | [redis 模块](modules/redis.md) |

### 并发与接口扩展

| 功能 | 使用文档 |
| --- | --- |
| 分布式锁与事务边界 | [lock 模块](modules/lock.md) |
| 注解限流与参数表达式 | [rate-limiter 模块](modules/rate-limiter.md) |
| HTTP 请求解密、响应加密及 RSA 协议 | [crypto 模块](modules/crypto.md) |

[快速开始](quick-start.md) · [模块总览](modules.md) · [测试验证结果](testing.md) · [返回主文档](../README.md)
