# 参数校验

Web Starter 已引入 Bean Validation。在模型字段上声明约束，在接口参数上添加 @Valid 或 @Validated，即可校验请求内容。

## 功能说明

校验规则写在字段或方法参数的注解中。接口通过 `@Validated` 或 `@Valid` 触发校验，失败时默认返回业务码 -5。

### 校验分组

| 功能 | 使用入口 |
| --- | --- |
| 创建场景约束 | `CreateGroup` |
| 更新场景约束 | `UpdateGroup` |
| 查询场景约束 | `QueryGroup` |

### 集合、枚举与业务校验

| 功能 | 使用入口 |
| --- | --- |
| 集合及元素的级联校验 | `ValidationList<T>` |
| 枚举项或枚举 getter 值校验 | `@EnumPattern` |
| 方法内主动校验及条件异常 | `ValidatorUtils` |

## 基础与分组校验

```java
import com.solo.framework.web.validation.CreateGroup;
import com.solo.framework.web.validation.UpdateGroup;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import lombok.Data;

/**
 * 按创建和更新场景声明约束的请求模型。
 */
@Data
public class UserRequest {

    @NotNull(message = "用户ID不能为空", groups = UpdateGroup.class)
    private Long id;

    @NotBlank(message = "用户名不能为空", groups = {CreateGroup.class, UpdateGroup.class})
    private String userName;

}
```

在 Controller 方法中指定当前分组。下面片段的输入输出模型均使用上面的 UserRequest。

```java
/**
 * 校验创建请求。
 *
 * @param request 创建参数
 * @return 已通过校验的参数
 */
@PostMapping("/users")
public UserRequest create(@Validated(CreateGroup.class) @RequestBody UserRequest request) {
    return request;
}
```

基础场景可直接使用 `@NotNull`、`@NotBlank`、`@Min`、`@Max`、`@Email` 等约束，并通过默认分组校验。

## 集合校验

ValidationList 实现 List，并在内部列表上声明 `@Valid`，适用于集合元素需要分组校验的请求。

```java
/**
 * 校验批量创建参数及集合元素。
 *
 * @param requests 用户列表
 * @return 已通过校验的列表
 */
@PostMapping("/users/batch")
public List<UserRequest> createBatch(
        @Validated(CreateGroup.class)
        @NotEmpty(message = "用户列表不能为空", groups = CreateGroup.class)
        @RequestBody ValidationList<UserRequest> requests) {
    return requests;
}
```

集合自身和元素上的约束应使用当前接口选择的分组。需要让方法参数上的 `@NotEmpty` 等约束执行时，在 Controller 类上添加 `@Validated(CreateGroup.class)`，启用 Spring 方法校验。

## 枚举校验

```java
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 示例用户类型。
 */
@Getter
@RequiredArgsConstructor
public enum UserType {

    NORMAL(1),
    VIP(2);

    private final Integer code;

}
```

请求字段使用 `@EnumPattern(type = UserType.class, fieldName = "code")` 按 `getCode()` 返回值匹配，字段值类型需与 getter 返回值一致。

```java
@NotNull(message = "用户类型不能为空")
@EnumPattern(type = UserType.class, fieldName = "code", message = "用户类型不在枚举范围内")
private Integer userType;
```

`fieldName` 为空白时按枚举项的 `toString()` 与输入字符串匹配。null 值通过枚举约束，必填要求通过非空注解表达。

## 程序化校验

ValidatorUtils 在调用时从框架上下文获取 Validator，支持分组。

```java
ValidatorUtils.validate(request, CreateGroup.class);
ValidatorUtils.isTrue(duplicate, UserErrorCode.USER_ALREADY_EXISTS);
ValidatorUtils.isNull(user, UserErrorCode.USER_NOT_FOUND);
```

| 使用入口 | 抛出异常的条件 |
|------|----------------|
| `isTrue` | 条件为 true |
| `isFalse` | 条件为 false |
| `isNull` | 对象为 null |
| `isBlank` | 字符串为 null 或空白 |
| `isEmpty` | 集合或 Map 为 null 或空 |

条件方法使用应用的 IErrorCode，支持消息占位参数。`validate` 的约束失败使用业务码 `-5`。校验错误的字段名显示和国际化配置见 [全局异常处理](exceptions.md)。

[Web 模块](../modules/web.md) · [功能导航](../features.md) · [快速开始](../quick-start.md) · [返回主文档](../../README.md)
