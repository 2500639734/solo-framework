package com.solo.framework.core.context;

import com.alibaba.ttl.TransmittableThreadLocal;
import com.solo.framework.core.user.LoginUser;

/**
 * 管理当前执行用户，可在 TTL 包装的任务中传播，结束时由调用链清理。
 */
public class SoloFrameworkUserContextHolder {

    private static final TransmittableThreadLocal<LoginUser<?>> USER_HOLDER =
            new TransmittableThreadLocal<>();

    /**
     * 设置用户信息
     *
     * @param user 当前方法使用的 user
     */
    public static void setUser(LoginUser<?> user) {
        USER_HOLDER.set(user);
    }

    /**
     * 获取用户信息
     *
     * @return 当前用户，未设置时为空
     */
    public static LoginUser<?> getUser() {
        return USER_HOLDER.get();
    }

    /**
     * 清除用户信息
     */
    public static void clear() {
        USER_HOLDER.remove();
    }

}
