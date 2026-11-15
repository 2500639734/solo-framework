package com.solo.framework.core.util;

import com.solo.framework.core.context.SoloFrameworkContextHolder;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import org.springframework.core.env.Environment;

/**
 * 通过框架上下文读取激活环境。
 */
public final class EnvironmentUtils {

    /**
     * 工具类仅提供静态方法，限制外部实例化。
     */
    private EnvironmentUtils() {}

    /**
     * 获取激活环境，未配置时使用 Spring 默认环境。
     *
     * @return 激活环境名称数组
     */
    public static String[] getActiveProfiles() {
        // 优先读取激活环境，空配置时回退到 Spring 默认环境。
        Environment environment =
                SoloFrameworkContextHolder.getApplicationContext().getEnvironment();
        String[] profiles = environment.getActiveProfiles();
        return profiles.length == 0 ? environment.getDefaultProfiles() : profiles;
    }

    /**
     * 获取首个激活环境，空集合返回 unknown。
     *
     * @return 首个激活环境名称
     */
    public static String getActiveProfile() {
        String[] profiles = getActiveProfiles();
        return profiles.length == 0 ? "unknown" : profiles[0];
    }

    /**
     * 获取保持声明顺序的环境集合。
     *
     * @return 保持声明顺序的环境名称集合
     */
    public static Set<String> getActiveProfilesSet() {
        return new LinkedHashSet<>(Arrays.asList(getActiveProfiles()));
    }

    /**
     * 在全部激活环境中忽略大小写查找指定名称。
     *
     * @param profile 待检查环境名称
     * @return 满足上述条件时返回 true，否则返回 false
     */
    public static boolean isProfile(String profile) {
        return profile != null
                && Arrays.stream(getActiveProfiles()).anyMatch(profile::equalsIgnoreCase);
    }

}
