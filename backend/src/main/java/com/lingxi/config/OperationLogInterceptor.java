package com.lingxi.config;

import com.lingxi.entity.OperationLog;
import com.lingxi.security.LoginUser;
import com.lingxi.service.OperationLogService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Map;

/**
 * 管理端写操作留痕拦截器。
 *
 * <p>只拦截 /api/admin 下的非 GET 请求；动作优先取接口上的 {@link Operation} 摘要，
 * 对象取请求路径与查询串；日志写入失败被吞掉，避免影响业务响应。</p>
 */
@Component
@RequiredArgsConstructor
public class OperationLogInterceptor implements HandlerInterceptor {

    private static final String START_ATTRIBUTE = "lingxi-operation-log-start";

    private static final Map<String, String> MODULE_NAMES = Map.ofEntries(
            Map.entry("users", "用户管理"),
            Map.entry("logs", "操作日志"),
            Map.entry("tasks", "任务管理"),
            Map.entry("task-runs", "任务运行"),
            Map.entry("orders", "订单管理"),
            Map.entry("refunds", "退款审核"),
            Map.entry("reconciliation", "对账管理"),
            Map.entry("payments", "支付平台"),
            Map.entry("credits", "积分管理"),
            Map.entry("coupons", "优惠券管理"),
            Map.entry("plans", "订阅套餐"),
            Map.entry("subscription-plans", "订阅套餐"),
            Map.entry("redeem-codes", "兑换码"),
            Map.entry("referrals", "推荐管理"),
            Map.entry("moderation", "敏感词库"),
            Map.entry("moderation-words", "敏感词库"),
            Map.entry("models", "模型管理"),
            Map.entry("model-catalogs", "模型管理"),
            Map.entry("model-channels", "模型渠道"),
            Map.entry("providers", "平台接入"),
            Map.entry("billing-rules", "计费规则"),
            Map.entry("settings", "系统设置"),
            Map.entry("usage", "用量记录"),
            Map.entry("usages", "用量记录"),
            Map.entry("reports", "数据报表"),
            Map.entry("monitor", "实时监控"),
            Map.entry("dashboard", "仪表盘")
    );

    private final OperationLogService operationLogService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (shouldRecord(request, handler)) {
            request.setAttribute(START_ATTRIBUTE, System.currentTimeMillis());
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
                                Exception ex) {
        Object started = request.getAttribute(START_ATTRIBUTE);
        if (!(started instanceof Long start)) {
            return;
        }
        try {
            operationLogService.record(buildLog(request, handler, start, ex));
        } catch (Exception ignored) {
            // 日志写入失败不应改变业务响应
        }
    }

    private boolean shouldRecord(HttpServletRequest request, Object handler) {
        if (!(handler instanceof HandlerMethod)) {
            return false;
        }
        String method = request.getMethod();
        if ("GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method)
                || "OPTIONS".equalsIgnoreCase(method)) {
            return false;
        }
        return request.getRequestURI().contains("/api/admin/");
    }

    private OperationLog buildLog(HttpServletRequest request, Object handler, long started, Exception ex) {
        String uri = request.getRequestURI();
        String query = request.getQueryString();
        String method = request.getMethod();
        OperationLog log = new OperationLog();
        log.setOperatorId(operatorId());
        log.setOperator(operatorName());
        log.setModule(resolveModule(uri));
        log.setAction(resolveAction(handler, method));
        log.setTarget(limit(uri + (StringUtils.hasText(query) ? "?" + query : ""), 255));
        log.setIp(resolveIp(request));
        log.setResult(ex == null ? "SUCCESS" : "FAILED");
        String exceptionSummary = ex == null ? "" : " | " + String.valueOf(ex.getMessage());
        log.setDetail(limit(method + " " + uri + exceptionSummary, 1000));
        log.setDurationMs((int) Math.min(Integer.MAX_VALUE, Math.max(0, System.currentTimeMillis() - started)));
        return log;
    }

    private Long operatorId() {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof Authentication authentication
                && authentication.getPrincipal() instanceof LoginUser user) {
            return user.getId();
        }
        return 0L;
    }

    private String operatorName() {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof Authentication authentication
                && authentication.getPrincipal() instanceof LoginUser user
                && StringUtils.hasText(user.getUsername())) {
            return user.getUsername();
        }
        return "system";
    }

    private String resolveModule(String uri) {
        String path = uri.substring(uri.indexOf("/api/admin/") + "/api/admin/".length());
        int slash = path.indexOf('/');
        String segment = slash > 0 ? path.substring(0, slash) : path;
        return MODULE_NAMES.getOrDefault(segment, StringUtils.hasText(segment) ? segment : "管理后台");
    }

    private String resolveAction(Object handler, String httpMethod) {
        if (handler instanceof HandlerMethod handlerMethod) {
            Operation operation = AnnotationUtils.findAnnotation(handlerMethod.getMethod(), Operation.class);
            if (operation != null && StringUtils.hasText(operation.summary())) {
                return limit(operation.summary(), 64);
            }
        }
        return switch (httpMethod) {
            case "POST" -> "新增";
            case "PUT" -> "更新";
            case "PATCH" -> "变更状态";
            case "DELETE" -> "删除";
            default -> httpMethod;
        };
    }

    private String resolveIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(forwarded)) {
            return limit(forwarded.split(",")[0].trim(), 64);
        }
        String real = request.getHeader("X-Real-IP");
        if (StringUtils.hasText(real)) {
            return limit(real.trim(), 64);
        }
        return limit(String.valueOf(request.getRemoteAddr()), 64);
    }

    private String limit(String value, int max) {
        if (value == null) {
            return "";
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
