package com.lingxi.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingxi.common.BusinessException;
import com.lingxi.common.ResultCode;
import com.lingxi.entity.OperationLog;
import com.lingxi.mapper.OperationLogMapper;
import com.lingxi.security.SecurityUtils;
import com.lingxi.service.OperationLogService;
import com.lingxi.vo.OperationLogVO;
import com.lingxi.vo.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 管理端操作日志实现。查询接口校验管理员角色，写入口供拦截器调用。
 */
@Service
@RequiredArgsConstructor
public class OperationLogServiceImpl implements OperationLogService {

    private static final int MAX_PAGE_SIZE = 100;

    private final OperationLogMapper mapper;

    @Override
    @Transactional(readOnly = true)
    public PageResult<OperationLogVO> list(int page, int size, String keyword, String module, String result,
                                           String startDate, String endDate) {
        requireAdmin();
        long current = Math.max(1, page);
        long pageSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        LambdaQueryWrapper<OperationLog> wrapper = new LambdaQueryWrapper<OperationLog>()
                .eq(StringUtils.hasText(module), OperationLog::getModule, trimToNull(module))
                .eq(StringUtils.hasText(result), OperationLog::getResult, trimToNull(result))
                .ge(parseStartDate(startDate) != null, OperationLog::getCreatedAt, parseStartDate(startDate))
                .lt(parseEndDate(endDate) != null, OperationLog::getCreatedAt, parseEndDate(endDate))
                .and(StringUtils.hasText(keyword), inner -> inner
                        .like(OperationLog::getOperator, keyword.trim())
                        .or().like(OperationLog::getTarget, keyword.trim())
                        .or().like(OperationLog::getDetail, keyword.trim()))
                .orderByDesc(OperationLog::getCreatedAt)
                .orderByDesc(OperationLog::getId);
        Page<OperationLog> resultPage = mapper.selectPage(new Page<>(current, pageSize), wrapper);
        List<OperationLogVO> records = resultPage.getRecords().stream()
                .map(OperationLogVO::from)
                .collect(Collectors.toList());
        return PageResult.of(records, resultPage.getTotal(), current, pageSize);
    }

    @Override
    @Transactional(readOnly = true)
    public OperationLogVO.Stats stats() {
        requireAdmin();
        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        LocalDateTime weekAgo = LocalDateTime.now().minusDays(7);
        long today = mapper.selectCount(new LambdaQueryWrapper<OperationLog>()
                .ge(OperationLog::getCreatedAt, todayStart));
        long failed = mapper.selectCount(new LambdaQueryWrapper<OperationLog>()
                .eq(OperationLog::getResult, "FAILED"));
        List<OperationLog> recent = mapper.selectList(new LambdaQueryWrapper<OperationLog>()
                .ge(OperationLog::getCreatedAt, weekAgo)
                .select(OperationLog::getOperator));
        List<OperationLog> all = mapper.selectList(new LambdaQueryWrapper<OperationLog>()
                .select(OperationLog::getModule));
        OperationLogVO.Stats stats = new OperationLogVO.Stats();
        stats.setToday(today);
        stats.setFailed(failed);
        stats.setOperators(recent.stream().map(OperationLog::getOperator)
                .filter(StringUtils::hasText).distinct().count());
        stats.setModules(all.stream().map(OperationLog::getModule)
                .filter(StringUtils::hasText).distinct().count());
        stats.setModuleOptions(all.stream().map(OperationLog::getModule)
                .filter(StringUtils::hasText).distinct().sorted().collect(Collectors.toList()));
        return stats;
    }

    @Override
    public void record(OperationLog log) {
        mapper.insert(log);
    }

    private void requireAdmin() {
        if (!"ADMIN".equals(SecurityUtils.getLoginUser().getRole())) {
            throw new BusinessException(ResultCode.ADMIN_REQUIRED);
        }
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private LocalDateTime parseStartDate(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim()).atStartOfDay();
        } catch (Exception ignored) {
            return null;
        }
    }

    private LocalDateTime parseEndDate(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim()).plusDays(1).atStartOfDay();
        } catch (Exception ignored) {
            return null;
        }
    }
}
