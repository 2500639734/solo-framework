# rate-limiter 模块

适用于本目录，通用规则见根目录 [AGENTS.md](../AGENTS.md)。

## 职责与开发约定

- 通过 `@RateLimiter` 与 Spring AOP 提供 Redis 方法限流，生产代码依赖 redis 和 web。
- `solo.framework.rate-limiter.enabled` 默认开启，应用提供 RedissonClient 后装配切面。
- 键使用 core 的方法注解与受信 SpEL 解析，明确参数所在的实际目标方法，空白键在访问 Redis 前拒绝。
- 配额及窗口为正数，令牌获取成功后调用业务，失败使用注解指定的业务码和公开提示。
- 保持 Redisson 同一键首次初始化规则，普通业务方法异常继续向调用方传播。

## 测试与验收重点

| 功能 | 验证内容 |
| --- | --- |
| 自动配置 | 开关、客户端条件和应用自定义切面 |
| 代理与表达式 | 真实 Spring 代理调用、参数键、空键及空白键 |
| 令牌结果 | 成功调用、令牌不足、业务错误码及原方法结果 |

代理行为通过经过 Spring 代理的 Bean 验证。使用说明见 [rate-limiter.md](../docs/modules/rate-limiter.md)。
