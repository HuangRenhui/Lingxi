package com.lingxi.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.lingxi.common.Result;
import com.lingxi.common.ResultCode;
import com.lingxi.service.SystemSettingService;
import com.lingxi.vo.SystemSettingVO;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * 维护模式过滤器：{@code system_setting.maintenance=true} 时拦截普通用户的业务请求。
 *
 * <p>注册在 JWT 过滤器之后，可直接读取 SecurityContext 中的角色；管理员与匿名白名单放行，
 * 保证管理员仍能进入后台关闭维护模式。配置读取复用 {@link SystemSettingService#getRuntime()} 的短时缓存。</p>
 */
@Slf4j
@Component
public class MaintenanceFilter extends OncePerRequestFilter {

    /**
     * 维护模式下仍放行的路径：认证通道（保证管理员可登录并关闭维护）、健康检查与支付回调、WebSocket 握手。
     * 这些接口的安全性与维护策略无关，不能因维护模式中断登录与回调。
     */
    private static final Set<String> PASSTHROUGH_PATHS = new HashSet<>(Arrays.asList(
            "/api/auth/login",
            "/api/auth/admin-login",
            "/api/auth/logout",
            "/api/auth/refresh",
            "/api/auth/email-code",
            "/api/health",
            "/api/pay/callback"
    ));

    private final SystemSettingService systemSettingService;
    private final ObjectMapper objectMapper = buildObjectMapper();

    public MaintenanceFilter(SystemSettingService systemSettingService) {
        this.systemSettingService = systemSettingService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        // 预检请求与非 API 路径（静态资源、文档、WS 握手）不参与维护拦截。
        if (HttpMethod.OPTIONS.matches(request.getMethod()) || !request.getRequestURI().startsWith("/api/")) {
            filterChain.doFilter(request, response);
            return;
        }
        SystemSettingVO settings = systemSettingService.getRuntime();
        // 配置未就绪时放行，避免设置表故障拖垮全站。
        if (settings == null || !settings.isMaintenance()) {
            filterChain.doFilter(request, response);
            return;
        }
        if (PASSTHROUGH_PATHS.contains(request.getRequestURI()) || isAdmin()) {
            filterChain.doFilter(request, response);
            return;
        }
        log.debug("Maintenance mode blocked request: {}", request.getRequestURI());
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(), Result.error(ResultCode.MAINTENANCE_MODE));
    }

    private boolean isAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getAuthorities() == null) {
            return false;
        }
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            if ("ROLE_ADMIN".equals(authority.getAuthority())) {
                return true;
            }
        }
        return false;
    }

    private static ObjectMapper buildObjectMapper() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        return mapper;
    }
}
