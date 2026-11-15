package com.solo.framework.web.trace;

import cn.hutool.core.util.StrUtil;
import com.solo.framework.core.constant.SoloFrameworkRequestHeaderConstant;
import java.util.UUID;
import javax.servlet.http.HttpServletRequest;

/**
 * 优先读取请求头并按需创建链路标识的默认实现。
 */
public class DefaultSoloFrameworkTraceId implements ISoloFrameworkTraceId {

    /**
     * 获取traceId, 如果为空就生成一个
     *
     * @param request 当前请求
     * @return 请求中的有效链路标识或新生成的标识
     */
    @Override
    public String getTraceId(HttpServletRequest request) {
        // 优先使用请求中的链路标识，缺少时按现有规则生成。
        String traceId = request.getHeader(SoloFrameworkRequestHeaderConstant.X_REQUEST_ID);

        if (StrUtil.isBlank(traceId)) {
            traceId = UUID.randomUUID().toString();
        }

        return traceId;
    }

}
