package com.solo.framework.web.user;

import com.solo.framework.core.user.ISoloFrameworkUser;
import com.solo.framework.core.user.LoginUser;

/**
 * 未提供业务用户解析器时使用的默认系统用户实现。
 */
public class DefaultSoloFrameworkUser implements ISoloFrameworkUser {

    /**
     * 创建默认系统用户，供未提供业务用户解析器的应用使用。
     *
     * @return 用户代码为system、名称为系统用户、企业标识为0的框架用户
     */
    @Override
    public LoginUser<?> getLoginUser() {
        LoginUser<?> loginUser = new LoginUser<>();
        loginUser.setUserCode("system");
        loginUser.setUserName("系统用户");
        loginUser.setEntId(0L);
        return loginUser;
    }

}
