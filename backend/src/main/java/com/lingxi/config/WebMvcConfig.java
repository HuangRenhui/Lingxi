package com.lingxi.config;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.web.servlet.error.ErrorController;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.HandlerTypePredicate;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.PathMatchConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.function.Predicate;

/**
 * 统一给业务 REST 控制器加 /api 前缀。
 *
 * <p>对外只暴露 /api：页面与前端静态资源由 Nginx 托管，后端不再提供 index.html。
 * 没有使用 {@code server.servlet.context-path}：它的作用域是整站，会把接口文档
 * （/doc.html、/v3/api-docs）也挪到 /api 下，前端代理与安全规则都得跟着改。
 * 这里按类型限定前缀范围：</p>
 * <ul>
 *   <li>仅 {@code com.lingxi} 包下的 {@code @RestController} 生效，springdoc / knife4j
 *       的文档端点保持在 /v3/api-docs、/swagger-ui.html、/doc.html，不会被二次加前缀；</li>
 *   <li>排除 {@link ErrorController}：容器错误转发目标固定为 /error，
 *       若被改成 /api/error，所有异常响应都会退化成 404。</li>
 * </ul>
 *
 * <p>WebSocket 的 HandlerMapping 独立于 {@code RequestMappingHandlerMapping}，
 * 不受此前缀影响，握手地址仍需单独注册（见 WebSocketConfig）。</p>
 */
@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final OperationLogInterceptor operationLogInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(operationLogInterceptor)
                .addPathPatterns("/api/admin/**", "/admin/**");
    }

    @Override
    public void configurePathMatch(PathMatchConfigurer configurer) {
        Predicate<Class<?>> predicate = HandlerTypePredicate.forBasePackage("com.lingxi")
                .and(HandlerTypePredicate.forAnnotation(RestController.class))
                // ErrorController 不能加前缀，否则容器转发的 /error 会变成 404
                .and(controllerType -> !ErrorController.class.isAssignableFrom(controllerType));
        configurer.addPathPrefix("/api", predicate);
    }
}
