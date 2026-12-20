package com.lingxi.config;

import com.lingxi.security.JwtAuthenticationFilter;
import com.lingxi.security.MaintenanceFilter;
import com.lingxi.security.RestAccessDeniedHandler;
import com.lingxi.security.RestAuthenticationEntryPoint;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 安全配置：无状态 JWT + 统一 JSON 异常响应。
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    /**
     * 无需 JWT 的匿名接口。
     *
     * <p>路径已包含 {@code /api} 前缀：前缀由 {@code WebMvcConfig} 的注解级
     * {@code addPathPrefix} 提供，而非 {@code server.servlet.context-path}，
     * 因此安全规则必须写完整 URI。</p>
     */
    private static final String[] WHITE_LIST = {
            // 健康检查供容器探活
            "/api/health",
            // 支付回调由渠道服务器发起，不携带 JWT；安全性由回调签名校验保证
            "/api/pay/callback",
            // 注销与刷新由 Controller 自行解析 Token：即使 Token 已过期也应返回统一业务错误而不是被过滤器拦截。
            "/api/auth/login",
            "/api/auth/logout",
            "/api/auth/refresh",
            "/api/auth/email-code",
            "/api/auth/register",
            // WebSocket 握手不携带 JWT；设备身份由配对令牌校验。握手地址不受注解前缀影响，
            // 但前端按 /api/ws/device 拼接，两个地址都需放行。
            "/ws/device",
            "/ws/device/**",
            "/api/ws/device",
            "/api/ws/device/**"
    };

    private static final List<String> DEFAULT_ALLOWED_ORIGINS =
            Collections.unmodifiableList(Arrays.asList("http://localhost:5173", "http://127.0.0.1:5173"));

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final MaintenanceFilter maintenanceFilter;
    private final RestAuthenticationEntryPoint authenticationEntryPoint;
    private final RestAccessDeniedHandler accessDeniedHandler;
    private final List<String> allowedOrigins;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter,
                          MaintenanceFilter maintenanceFilter,
                          RestAuthenticationEntryPoint authenticationEntryPoint,
                          RestAccessDeniedHandler accessDeniedHandler,
                          @Value("${lingxi.cors.allowed-origins:http://localhost:5173,http://127.0.0.1:5173}")
                          List<String> allowedOrigins) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.maintenanceFilter = maintenanceFilter;
        this.authenticationEntryPoint = authenticationEntryPoint;
        this.accessDeniedHandler = accessDeniedHandler;
        this.allowedOrigins = allowedOrigins;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        // 前后端通过 JWT 无状态认证，不依赖 Cookie/Session，因此关闭 CSRF 与 Session；
        // 注意：若未来引入 Cookie 认证，需重新评估 CSRF 防护。
        http
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // 浏览器跨域预检请求不携带凭证，必须放行，否则前端请求会在 OPTIONS 阶段被拦截。
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(WHITE_LIST).permitAll()
                        // 管理端接口在 URL 层再兜一层：即使新增的 Controller 忘记调用 requireAdmin()，
                        // 非管理员也只能拿到 403，避免因遗漏校验直接越权。
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        // 后端接口全部落在 /api 下（见 WebMvcConfig），必须携带 JWT。
                        .requestMatchers("/api/**").authenticated()
                        // 容器错误转发目标与接口文档由后端自身提供，必须放行；
                        // 页面与前端静态资源由 Nginx 托管，不经过后端，无需在此登记。
                        .requestMatchers("/error", "/doc.html", "/swagger-ui.html", "/swagger-ui/**",
                                "/v3/api-docs/**", "/swagger-resources/**", "/webjars/**").permitAll()
                        // 兜底拒绝：新增的非 /api 路径若忘记登记，默认匿名访问不了，
                        // 而不是像 permitAll 那样静默公开。
                        .anyRequest().denyAll())
                // 认证失败与权限不足分别交给两个 Handler，保证始终返回统一的 JSON 结构，
                // 而不是 Spring Security 默认的 HTML 登录页或空响应。
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                // JWT 过滤器需早于用户名密码过滤器执行，以便后续的认证判断能直接读取到 SecurityContext。
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                // 维护模式过滤器放在 JWT 之后，才能读取到角色判断是否放行管理员。
                .addFilterAfter(maintenanceFilter, JwtAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        // 允许来源从配置读取，默认仅放行本地前端；不允许使用 "*" 与凭证组合，避免任意站点携带凭证访问。
        List<String> origins = new ArrayList<>();
        if (allowedOrigins != null) {
            for (String origin : allowedOrigins) {
                if (origin != null && !origin.trim().isEmpty()) {
                    origins.add(origin.trim());
                }
            }
        }
        if (origins.isEmpty()) {
            origins.addAll(DEFAULT_ALLOWED_ORIGINS);
        }
        if (origins.contains("*")) {
            throw new IllegalStateException("lingxi.cors.allowed-origins 不允许配置 *，请改为具体来源");
        }
        configuration.setAllowedOrigins(origins);
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(Collections.singletonList("*"));
        configuration.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
