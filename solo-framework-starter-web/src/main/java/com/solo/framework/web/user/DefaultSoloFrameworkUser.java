package com.solo.framework.web.user;

import com.solo.framework.core.user.ISoloFrameworkUser;
import com.solo.framework.core.user.LoginUser;

/**
 * 登录用户信息接口的默认实现。
 */
public class DefaultSoloFrameworkUser implements ISoloFrameworkUser {

    /**
     * 获取登录用户信息
     *
     * @return 当前解析的登录用户信息
     */
    @Override
    public LoginUser<?> getLoginUser() {
        // 建立默认用户模型，供未提供业务用户解析器的应用使用。
        LoginUser<?> loginUser = new LoginUser<>();
        loginUser.setUserCode("system");
        loginUser.setUserName("系统用户");
        loginUser.setEntId(0L);
        return loginUser;
    }

}
