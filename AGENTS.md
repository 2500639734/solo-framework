# Solo Framework 开发指南

本文件适用于整个仓库。修改子目录前，阅读该目录的 `AGENTS.md`，将其中的模块约定与本文件一起应用。用户当前指令优先。

## 项目介绍

Solo Framework 以 Maven 多模块 Spring Boot Starter 提供可组合的应用基础能力。技术基线为 Java 8、Spring Boot 2.5.7、Maven 3.6.0，Java 包前缀为 `com.solo.framework`，Servlet 和校验 API 使用 `javax.*`。

依赖版本由根 `pom.xml` 管理，自动配置入口位于各模块的 `src/main/resources/META-INF/spring.factories`。版本调整需核对根工程、子模块 parent、模块依赖及文档示例。

## 模块与目录

| 模块目录 | 职责 | 框架直接依赖 |
| --- | --- | --- |
| [common](solo-framework-starter-common/AGENTS.md) | 对象、集合、日志、反射、时间和编解码工具 | — |
| [core](solo-framework-starter-core/AGENTS.md) | 根配置、Spring 上下文、用户与 TraceId、表达式和线程池 | common |
| [web](solo-framework-starter-web/AGENTS.md) | MVC、统一响应、校验、接口文档、JSON、日志及 HTTP 客户端 | core |
| [mts](solo-framework-starter-mts/AGENTS.md) | MyBatis-Plus、数据源、实体、分页、审计和 SQL 插件 | core |
| [redis](solo-framework-starter-redis/AGENTS.md) | Redisson 缓存、集合、消息、计数及限流工具 | core |
| [lock](solo-framework-starter-lock/AGENTS.md) | 分布式锁与 Spring 事务模板 | redis |
| [rate-limiter](solo-framework-starter-rate-limiter/AGENTS.md) | 方法注解限流与 Spring AOP | redis、web |
| [crypto](solo-framework-starter-crypto/AGENTS.md) | HTTP 请求解密、响应加密及协议扩展 | web |

表中列出生产代码的直接框架依赖。web 对 mts 的分页响应适配通过反射完成，mts 在 web POM 中为测试依赖。

- [README.md](README.md) 提供项目入口、架构图和版本更新日志。
- 修改 README 或使用文档前阅读 [docs/AGENTS.md](docs/AGENTS.md)。模块指南位于 `docs/modules/`，功能说明位于 `docs/features/`。
- `scripts/run-local-tests.py` 执行完整测试并准备集成测试环境变量。

## 工作方式

- 使用中文沟通，先给结论，再给依据，说明具体改动和验证结果。
- 开始前检查 `git status --short`，在用户已有改动上继续工作。
- 用户只要求分析时先给方案，用户要求一步步处理时完成当前步骤。
- 采用完成需求所需的最小改动，优先复用现有实现，保持无关代码的结构和格式。
- 提交、推送和不可逆操作按用户明确授权执行。默认使用 local 环境，生产环境操作需要用户指定。

## 开发规范

- 保持 Java 8 和既有 Spring Boot API 兼容，沿用现有类名、包结构和配置命名。
- 类、接口、构造器及方法使用多行 Javadoc，说明用途、参数、返回值和关键约束。业务步骤与复杂逻辑使用简短中文单行注释，分区分隔注释保持单行。
- 使用四空格缩进和有意义的变量名，长调用按语法结构换行。注释解释意图和约束，避免逐句复述代码。
- 保持模块依赖方向及按需引入方式。第三方库复用根 POM 的版本管理，可选库保持按需使用。
- 自动配置同时考虑默认状态、显式开启、显式关闭和应用自定义 Bean。配置属性默认值、条件注解与实际注册行为应一致。
- 保持已有公共 API、配置名和日志语义的兼容性。需求要求改变行为时，同时调整调用方、测试和使用文档。
- 客户端、数据源和事务管理器复用应用提供的实例，资源所有权及关闭责任在 API 中说明。
- 密钥、密码、令牌、签名、兑换码和受保护正文通过脱敏示例展示，日志按字段与接口规则过滤。业务密钥由应用管理，测试凭证经环境变量传入。

## 测试规范

命令在仓库根目录执行。

| 检查范围 | 命令 |
| --- | --- |
| 单元测试 | `mvn test` |
| 指定模块及依赖 | `mvn -pl solo-framework-starter-web -am test`，模块名按改动替换 |
| 开关回归 | `mvn -pl solo-framework-starter-web -am test -Dtest=FeatureSwitchIntegrationTest -DfailIfNoTests=false` |
| 完整测试及覆盖率 | `python3 scripts/run-local-tests.py` |

- 功能与缺陷修复补充对应测试，覆盖正常输入、边界、失败路径和已有行为。测试类与方法提供 Javadoc，关键准备、执行、断言和清理步骤使用中文注释。
- 自动装配与开关变更通过实际 Spring 上下文验证，涉及 MVC 页面或接口时同时检查 HTTP 行为。
- 测试结束后恢复静态配置、线程上下文和日志状态，关闭用例创建的客户端、线程池及 HTTP 服务。
- MySQL、Redis 集成测试通过 `solo.it.enabled=true` 启用，连接 `127.0.0.1:3306` 和 `127.0.0.1:6379`。使用随机标识的 `solo_framework_it_` 数据库及 `solo:it:` 键并清理。
- 连接凭证使用 `SOLO_IT_MYSQL_USER`、`SOLO_IT_MYSQL_PASSWORD`、`SOLO_IT_REDIS_PASSWORD`。MySQL 账户需要创建和删除测试库的权限。
- 脚本默认尝试读取 mysql、redis 容器配置，容器名可用 `SOLO_IT_MYSQL_CONTAINER`、`SOLO_IT_REDIS_CONTAINER` 指定。脚本以离线 Maven 执行，缓存缺少依赖时可使用 `mvn clean verify -Dsolo.it.enabled=true`。

## 验收标准

1. 通过正常调用入口完成需求，兼容已有调用、配置、自定义 Bean 及传递依赖。
2. 代码改动通过受影响测试。声明完整回归通过时执行上述集成测试命令，核对各模块 Surefire 报告的失败、错误和跳过数均为 0。
3. 根 POM 要求每个模块的行覆盖率、分支覆盖率均为 100%。核对 `target/site/jacoco/jacoco.xml`，Lombok 生成代码按 `lombok.config` 的 Generated 标记过滤。
4. 文档改动检查功能、默认值、示例、链接、锚点和表格。测试结果页的数据来自实际报告，执行范围和验证缺口在交付时说明。
5. 交付前检查 `git diff --check` 和最终 diff，确保差异只包含需求相关文件，并检查构建缓存、测试临时文件和敏感内容是否混入。
