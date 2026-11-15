# 测试与覆盖率

> 说明单元测试、Redis/MySQL 集成测试、覆盖率检查和源码构建方式。

---

## 测试范围

测试覆盖 common、core、web、mts、redis、lock、rate-limiter、crypto 八个模块的手写 Java 生产代码。各模块在 `src/test/java` 中维护自己的测试，测试资源位于 `src/test/resources`。

| 模块 | 主要场景 |
|------|----------|
| common | 复制、集合、排序、时间、比率、日志、反射、AES-GCM、Protostuff |
| core | 上下文层级、启动事件、环境、扫描、注解、表达式、TTL/MDC、线程池生命周期 |
| web | 自动装配、JSON、统一响应、异常、校验、国际化、用户与链路、日志、Excel 与 HTTP 工具 |
| web 远程调用 | 两种客户端调用本机 HTTP 服务、拦截器、TraceId、媒体类型、缓存和传输异常 |
| mts | 数据源、字段与排序、分页、审计填充、乐观锁、逻辑删除、SQL 模板和查询限行 |
| redis | 条件写入、TTL、集合、消息、计数、扫描、GEO、有序集合及跨客户端限流 |
| lock | 锁顺序、竞争、中断、失败清理、真实提交回滚、外层事务及跨客户端并发 |
| rate-limiter | 装配开关、Spring 代理、表达式、键校验、成功及限流错误 |
| crypto | RSA 分段、信封与大小边界、MVC 转换、注解、异步包装、流类型拒绝及错误日志保护 |

用例检查正常结果、空值、边界值、异常和配置分支。对于模板读取失败、日志组件异常等情况，测试中模拟相应故障并检查处理结果。

## 测试代码约定

- Java 使用四空格缩进，长表达式按语法结构换行，逻辑步骤间留空行。
- 类体在首个成员前和末个成员后保留空行。
- 类、接口、枚举、构造器和方法使用多行 Javadoc，说明用途、参数、结果及关键约束。
- 关键代码块使用中文单行注释，说明测试准备、执行、断言和清理。
- 测试结束后恢复静态配置、线程上下文、日志配置和用例创建的外部资源。

## 单元测试

```bash
mvn test
```

实际 Redis/MySQL 场景通过 `solo.it.enabled=true` 启用，普通单元测试运行时显示为跳过。

## 完整集成测试

启动本机 `127.0.0.1:6379` Redis 和 `127.0.0.1:3306` MySQL，配置连接账户后执行。

```bash
python3 scripts/run-local-tests.py
```

脚本使用本地 Maven 缓存执行 `clean verify -Dsolo.it.enabled=true`。凭证通过子进程环境传递，MySQL 账户需要创建和删除测试库的权限。

| 环境变量 | 用途 |
|----------|------|
| `SOLO_IT_MYSQL_USER` | MySQL 用户，缺省 root |
| `SOLO_IT_MYSQL_PASSWORD` | MySQL 密码，未设置时尝试本地容器的 MYSQL_ROOT_PASSWORD |
| `SOLO_IT_REDIS_PASSWORD` | Redis 密码，未设置时尝试本地容器启动参数或挂载配置 |
| `SOLO_IT_MYSQL_CONTAINER` | MySQL 容器名，缺省 mysql |
| `SOLO_IT_REDIS_CONTAINER` | Redis 容器名，缺省 redis |

集成测试创建随机标识的 `solo_framework_it_` 数据库及 `solo:it:` 键，结束时清理对应测试数据。锁事务测试使用两个 Redis 客户端和实际 JDBC 事务检查竞争、回滚及提交可见性。

## 覆盖率验收

JaCoCo 随测试收集执行数据，在 `verify` 阶段生成报告和执行门禁。每个模块的手写生产代码行覆盖率与分支覆盖率均要求为 100%。Lombok 生成方法通过 Generated 标记按 JaCoCo 标准规则过滤。

每次运行重新生成执行数据。报告位于各模块的以下目录。

| 产物 | 位置 |
|------|------|
| HTML 覆盖率报告 | `target/site/jacoco/index.html` |
| 机器可读报告 | `target/site/jacoco/jacoco.xml`、`jacoco.csv` |
| 测试明细 | `target/surefire-reports` |

完整检查时启用集成测试并执行 clean verify，确认所有模块的测试通过，没有失败、错误或跳过的用例，且覆盖率达到要求。

## 源码构建与安装

配置相同的本地集成测试环境，并通过上述环境变量提供连接凭证后，可通过 Maven 安装框架到本地仓库。

```bash
mvn clean install -Dsolo.it.enabled=true
```

构建同时附加源码包。应用随后通过统一的 `solo-framework.version` 引用各 Starter，接入步骤见 [快速开始](quick-start.md)。

## 相关文档

- [快速开始](quick-start.md)
- [模块总览](modules.md)
- [功能导航](features.md)
- [返回主文档](../README.md)
