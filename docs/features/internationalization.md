# 国际化

启用国际化后，响应和校验提示可按请求语言从消息资源中读取。应用通过消息文件维护中文、英文等不同语言的提示。

## 配置说明

配置前缀为 `solo.framework.web.internation`。

消息键解析默认关闭。需要按语言读取消息资源时，在 application.yml 中显式设置 enabled=true。

```yaml
solo:
  framework:
    web:
      internation:
        enabled: true
        base-names:
          - i18n/solo-framework_messages
          - i18n/messages
          - i18n/validation/messages
        encoding: UTF-8
        locale-resolver: SESSION
        locale: zh_CN
```

### 启用与语言选择

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `enabled` | `false`，关闭 | 开启后注册框架消息源、语言解析器和切换接口，并启用消息键解析 |
| `locale-resolver` | `SESSION` | SESSION 或 COOKIE |
| `locale` | `Locale.CHINA` | 默认语言区域 |

### 消息资源

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `base-names` | 示例中的三个资源路径 | classpath 消息资源名，省略扩展名 |
| `encoding` | `UTF-8` | 资源编码 |

未填写 enabled 或设为 false 时，框架国际化组件关闭，响应提示保持原文。开启后，应用提供 MessageSource 或 LocaleResolver Bean 时使用应用实例。

## 消息资源

在 `src/main/resources/i18n` 中组织业务资源。框架提供的通用错误消息可与业务消息资源组合使用。

`messages_zh_CN.properties` 示例。

```properties
user.not.found.message=用户不存在
user.name.required=用户名不能为空
```

`messages_en_US.properties` 示例。

```properties
user.not.found.message=User not found
user.name.required=User name is required
```

默认资源可使用 `messages.properties` 提供回退值。框架通用错误码通过 `solo-framework_messages` 资源解析，例如 `success.message`。

## 业务错误码

```java
import com.solo.framework.web.enums.IErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 使用消息键的业务错误契约。
 */
@Getter
@RequiredArgsConstructor
public enum UserErrorCode implements IErrorCode {

    USER_NOT_FOUND(-1001, "user.not.found.message");

    private final Integer code;
    private final String message;

}
```

抛出 `new IErrorException(UserErrorCode.USER_NOT_FOUND)` 后，统一响应按当前 Locale 解析公开提示。

## 语言切换

```http
GET http://localhost:8080/solo-framework/set-locale?lang=en-US
```

`lang` 按语言标签解析，例如 `zh-CN`、`en-US`。SESSION 策略通过会话保存所选区域，COOKIE 策略通过 Cookie 保存，后续请求携带相应会话或 Cookie 继续使用所选语言。

## 消息工具

| 功能 | 使用入口 |
| --- | --- |
| 解析消息键，未命中时使用原键 | `SoloFrameworkMessageUtil.getInternationMessage(key)` |
| 提供缺省提示 | `getInternationMessage(key, fallback)` |
| 解析消息后替换 `{属性名}` | `getInternationPlaceholdersMessage(key, attributes)` |
| 仅执行属性占位替换 | `replacePlaceholders(text, attributes)` |

关闭国际化时消息工具返回调用方提供的原提示或缺省值。校验约束的属性参与占位符处理，例如长度范围和字段提示。

[Web 模块](../modules/web.md) · [功能导航](../features.md) · [快速开始](../quick-start.md) · [返回主文档](../../README.md)
