package com.solo.framework.mts.handler;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.solo.framework.core.context.SoloFrameworkUserContextHolder;
import com.solo.framework.core.user.LoginUser;
import com.solo.framework.mts.entity.BaseEntity;
import com.solo.framework.mts.enums.DeletedEnum;
import java.time.LocalDateTime;
import java.util.Objects;
import org.apache.ibatis.reflection.MetaObject;

/**
 * 基础实体创建及更新字段的 MyBatis 自动填充器。
 */
public class DefaultMetaObjectHandler implements MetaObjectHandler {

    /**
     * 按基础实体约定填充创建时间、版本、删除状态及当前用户审计信息。
     *
     * @param metaObject MyBatis 实体元对象
     */
    @Override
    public void insertFill(MetaObject metaObject) {
        // 仅为框架基础实体执行填充，其他实体沿用其自身规则。
        if (! needFill(metaObject)) {
            return;
        }

        // 同一次创建使用一致的审计时间和初始版本。
        LocalDateTime now = LocalDateTime.now();
        this.strictInsertFill(metaObject, "createdAt", LocalDateTime.class, now);
        this.strictInsertFill(metaObject, "lastModifiedAt", LocalDateTime.class, now);
        this.strictInsertFill(metaObject, "deleted", Integer.class, DeletedEnum.NORMAL.getValue());
        this.strictInsertFill(metaObject, "version", Integer.class, 1);

        // 存在当前用户时补充创建人和修改人信息。
        LoginUser<?> user = SoloFrameworkUserContextHolder.getUser();

        if (Objects.nonNull(user)) {
            this.strictInsertFill(metaObject, "creatorCode", String.class, user.getUserCode());
            this.strictInsertFill(metaObject, "creatorName", String.class, user.getUserName());
            this.strictInsertFill(metaObject, "modifierCode", String.class, user.getUserCode());
            this.strictInsertFill(metaObject, "modifierName", String.class, user.getUserName());
        }
    }

    /**
     * 按基础实体约定填充更新时间及当前用户审计信息。
     *
     * @param metaObject MyBatis 实体元对象
     */
    @Override
    public void updateFill(MetaObject metaObject) {
        // 仅处理框架基础实体，避免覆盖其他模型的字段策略。
        if (! needFill(metaObject)) {
            return;
        }

        // 更新审计时间，并根据当前用户补充修改人信息。
        LocalDateTime now = LocalDateTime.now();
        this.setFieldValByName("lastModifiedAt", now, metaObject);

        LoginUser<?> user = SoloFrameworkUserContextHolder.getUser();

        if (Objects.nonNull(user)) {
            this.setFieldValByName("modifierCode", user.getUserCode(), metaObject);
            this.setFieldValByName("modifierName", user.getUserName(), metaObject);
        }
    }

    /**
     * 是否需要注入字段
     *
     * @param metaObject 数据对象
     * @return 仅针对BaseEntity的子类进行注入
     */
    private boolean needFill(MetaObject metaObject) {
        Object originalObject = metaObject.getOriginalObject();
        return originalObject instanceof BaseEntity;
    }

}
