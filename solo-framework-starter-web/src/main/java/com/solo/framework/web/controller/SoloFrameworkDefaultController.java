package com.solo.framework.web.controller;

import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import java.util.Locale;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import lombok.Setter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.LocaleResolver;

/**
 * 框架提供的区域切换接口。
 */
@Api(tags = "框架默认内置控制器")
@RestController
@RequestMapping("/solo-framework")
public class SoloFrameworkDefaultController {

    @Setter(onMethod_ = {@Autowired})
    private LocaleResolver localeResolver;

    /**
     * 为当前请求更新区域配置并返回空响应。
     *
     * @param lang 目标语言区域
     * @param request 当前请求
     * @param response 当前响应
     * @return 不含业务正文的区域切换响应
     */
    @ApiOperation(value = "设置语言环境", notes = "基于当前的LocaleResolver环境解析器")
    @GetMapping("/set-locale")
    public ResponseEntity<Void> setLocale(
            @RequestParam String lang, HttpServletRequest request, HttpServletResponse response) {
        localeResolver.setLocale(request, response, Locale.forLanguageTag(lang));
        return ResponseEntity.ok().build();
    }

}
