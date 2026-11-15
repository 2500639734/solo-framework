# 快速开始

下面使用 Web Starter 创建一个返回统一 JSON 响应的接口。

## 前置要求

| 项目 | 要求 |
|------|------|
| Java | JDK 8 |
| Spring Boot | `2.5.7` |
| 构建工具 | Maven `3.6.0` |
| 框架依赖 | 应用配置的 Maven 仓库中已提供 `com.solo.framework` 对应版本 |

## 步骤 1 引入依赖

下面给出一个 Web 应用的完整 POM，使用框架 `1.0.0`。已有 Spring Boot 项目可直接添加其中的 Starter 依赖。

```xml
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>

    <parent>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-parent</artifactId>
        <version>2.5.7</version>
        <relativePath/>
    </parent>

    <groupId>com.example</groupId>
    <artifactId>solo-demo</artifactId>
    <version>1.0.0</version>

    <properties>
        <java.version>1.8</java.version>
        <solo-framework.version>1.0.0</solo-framework.version>
    </properties>

    <dependencies>
        <dependency>
            <groupId>com.solo.framework</groupId>
            <artifactId>solo-framework-starter-web</artifactId>
            <version>${solo-framework.version}</version>
        </dependency>
    </dependencies>

    <build>
        <plugins>
            <plugin>
                <groupId>org.springframework.boot</groupId>
                <artifactId>spring-boot-maven-plugin</artifactId>
            </plugin>
        </plugins>
    </build>
</project>
```

## 步骤 2 配置应用

在 `src/main/resources/application.yml` 中配置应用信息。

```yaml
spring:
  application:
    name: solo-demo

server:
  port: 8080

solo:
  framework:
    version: 1.0.0
```

Web Starter 自动装配接口文档、JSON 转换器、统一响应与异常处理、用户和链路过滤器、请求日志及远程客户端。需要按语言解析消息键时，设置 `solo.framework.web.internation.enabled=true`。

## 步骤 3 编写接口

在 `com.example.demo` 包创建启动类。

```java
package com.example.demo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 示例应用启动入口。
 */
@SpringBootApplication
public class DemoApplication {

    /**
     * 启动 Spring Boot 应用。
     *
     * @param args 启动参数
     */
    public static void main(String[] args) {
        SpringApplication.run(DemoApplication.class, args);
    }

}
```

在同一包或其子包创建 Controller。

```java
package com.example.demo;

import org.springframework.web.bind.annotation.*;

/**
 * 示例查询接口。
 */
@RestController
public class HelloController {

    /**
     * 返回指定名称的问候语。
     *
     * @param name 名称
     * @return 问候语
     */
    @GetMapping("/hello")
    public String hello(@RequestParam String name) {
        return "Hello, " + name;
    }

}
```

## 启动与访问

在应用目录执行启动命令。

```bash
mvn spring-boot:run
```

请求示例如下。

```http
GET http://localhost:8080/hello?name=Solo
```

响应包含业务数据、链路标识和毫秒时间戳，实际值按请求生成。

```json
{
  "code": 0,
  "message": "请求成功",
  "data": "Hello, Solo",
  "traceId": "abc-123-def-456",
  "timestamp": 1735200000000
}
```

接口文档可通过 `http://localhost:8080/swagger-ui/index.html` 或 `http://localhost:8080/doc.html` 访问。

## 继续接入

### 数据与并发

| 功能 | 使用文档 |
| --- | --- |
| 数据库、分页、逻辑删除和 SQL 日志 | [mts 模块](modules/mts.md) |
| Redis 客户端与缓存 | [redis 模块](modules/redis.md) |
| 分布式锁与事务 | [lock 模块](modules/lock.md) |
| 注解限流 | [rate-limiter 模块](modules/rate-limiter.md) |

### 接口协议与 Web 配置

| 功能 | 使用文档 |
| --- | --- |
| HTTP 自动加解密 | [crypto 模块](modules/crypto.md) |
| 其他 Web 配置和扩展 | [Web 模块](modules/web.md) |

[模块总览](modules.md) · [功能导航](features.md) · [测试验证结果](testing.md) · [返回主文档](../README.md)
