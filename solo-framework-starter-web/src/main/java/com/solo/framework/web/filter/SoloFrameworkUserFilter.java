package com.solo.framework.web.filter;

import com.solo.framework.core.context.SoloFrameworkUserContextHolder;
import com.solo.framework.core.user.ISoloFrameworkUser;
import com.solo.framework.core.user.LoginUser;
import java.io.IOException;
import javax.servlet.*;

/**
 * 用户信息过滤器 负责在请求开始时获取用户信息并放入上下文，请求结束时清除。
 */
public class SoloFrameworkUserFilter implements Filter {

    private final ISoloFrameworkUser soloFrameworkUser;

    /**
     * 使用调用方提供的参数创建当前适配器或数据对象。
     *
     * @param soloFrameworkUser 请求用户解析器
     */
    public SoloFrameworkUserFilter(ISoloFrameworkUser soloFrameworkUser) {
        this.soloFrameworkUser = soloFrameworkUser;
    }

    /**
     * 在请求调用链作用域中设置上下文，并在结束后执行清理。
     *
     * @param request 当前请求
     * @param response 当前响应
     * @param chain 过滤器调用链
     * @throws IOException 处理失败时继续向调用方传递
     * @throws ServletException 处理失败时继续向调用方传递
     */
    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        try {
            LoginUser<?> user = soloFrameworkUser.getLoginUser();
            SoloFrameworkUserContextHolder.setUser(user);
            chain.doFilter(request, response);
        } finally {
            SoloFrameworkUserContextHolder.clear();
        }
    }

}
