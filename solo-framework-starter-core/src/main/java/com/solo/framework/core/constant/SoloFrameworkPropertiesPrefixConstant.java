package com.solo.framework.core.constant;

/**
 * 框架配置前缀定义。
 */
public class SoloFrameworkPropertiesPrefixConstant {

    /**
     * 工具类仅提供静态方法，限制外部实例化。
     */
    private SoloFrameworkPropertiesPrefixConstant() {}

    public static final String SOLO_FRAMEWORK_PREFIX = "solo.framework";

    /******************************************* web prefix start *******************************************/
    public static final String SOLO_FRAMEWORK_WEB_PREFIX = SOLO_FRAMEWORK_PREFIX + ".web";

    /******************************************* web swagger prefix start *******************************************/
    public static final String SOLO_FRAMEWORK_WEB_SWAGGER_PREFIX =
            SOLO_FRAMEWORK_WEB_PREFIX + ".swagger";

    public static final String SOLO_FRAMEWORK_WEB_SWAGGER_CONCAT_PREFIX =
            SOLO_FRAMEWORK_WEB_PREFIX + ".concat";

    /******************************************* web fastjson prefix start *******************************************/
    public static final String SOLO_FRAMEWORK_WEB_FAST_JSON_PREFIX =
            SOLO_FRAMEWORK_WEB_PREFIX + ".fastjson";

    /******************************************* web response prefix start *******************************************/
    public static final String SOLO_FRAMEWORK_WEB_RESPONSE_PREFIX =
            SOLO_FRAMEWORK_WEB_PREFIX + ".response";

    /******************************************* web internation prefix start *******************************************/
    public static final String SOLO_FRAMEWORK_WEB_INTERNATION_PREFIX =
            SOLO_FRAMEWORK_WEB_PREFIX + ".internation";

    /******************************************* web remote prefix start *******************************************/
    public static final String SOLO_FRAMEWORK_WEB_REMOTE_PREFIX =
            SOLO_FRAMEWORK_WEB_PREFIX + ".remote";

    /******************************************* web user prefix start *******************************************/
    public static final String SOLO_FRAMEWORK_WEB_USER_PREFIX = SOLO_FRAMEWORK_WEB_PREFIX + ".user";

    /******************************************* web trace prefix start *******************************************/
    public static final String SOLO_FRAMEWORK_WEB_TRACE_PREFIX =
            SOLO_FRAMEWORK_WEB_PREFIX + ".trace";

    /******************************************* mts prefix start *******************************************/
    public static final String SOLO_FRAMEWORK_MTS_PREFIX = SOLO_FRAMEWORK_PREFIX + ".mts";

}
