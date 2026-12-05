package com.lingxi.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lingxi.common.BusinessException;
import com.lingxi.common.MoneyUtil;
import com.lingxi.common.ResultCode;
import com.lingxi.entity.UsageRecord;
import com.lingxi.entity.WalletTransaction;
import com.lingxi.mapper.UsageRecordMapper;
import com.lingxi.mapper.WalletTransactionMapper;
import com.lingxi.service.ReconciliationService;
import com.lingxi.vo.ReconciliationItemVO;
import com.lingxi.vo.ReconciliationVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * 对账服务实现：用量收费与钱包模型消费流水按维度汇总后比较。
 */
@Service
@RequiredArgsConstructor
public class ReconciliationServiceImpl implements ReconciliationService {

    private static final int MAX_RANGE_DAYS = 366;

    private final UsageRecordMapper usageRecordMapper;
    private final WalletTransactionMapper walletTransactionMapper;

    @Override
    @Transactional(readOnly = true)
    public ReconciliationVO reconcile(LocalDate start, LocalDate end,
                                      String groupBy, Long userId, String model) {
        LocalDate from = start == null ? LocalDate.now().minusDays(6) : start;
        LocalDate to = end == null ? LocalDate.now() : end;
        if (to.isBefore(from) || to.toEpochDay() - from.toEpochDay() > MAX_RANGE_DAYS) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        String dimension = normalizeGroupBy(groupBy);
        String modelFilter = StringUtils.hasText(model) ? model.trim() : null;
        LocalDateTime fromTime = from.atStartOfDay();
        LocalDateTime toTime = to.plusDays(1).atStartOfDay();

        Map<String, ReconciliationItemVO> grouped = new TreeMap<>();
        ReconciliationItemVO total = newItem("TOTAL", "合计");

        List<UsageRecord> usages = usageRecordMapper.selectList(new LambdaQueryWrapper<UsageRecord>()
                .eq(userId != null, UsageRecord::getUserId, userId)
                .eq(modelFilter != null, UsageRecord::getModel, modelFilter)
                .ge(UsageRecord::getCreatedAt, fromTime)
                .lt(UsageRecord::getCreatedAt, toTime)
                .orderByAsc(UsageRecord::getId));
        for (UsageRecord usage : usages) {
            String key = keyOf(dimension, usage.getUserId(), usage.getModel(), usage.getCreatedAt());
            ReconciliationItemVO item = grouped.computeIfAbsent(key,
                    ignored -> newItem(key, nameOf(dimension, key)));
            addUsage(item, usage);
            addUsage(total, usage);
        }

        List<WalletTransaction> transactions = walletTransactionMapper.selectList(
                new LambdaQueryWrapper<WalletTransaction>()
                        .eq(userId != null, WalletTransaction::getUserId, userId)
                        .eq(WalletTransaction::getType, "CONSUME")
                        .ge(WalletTransaction::getCreatedAt, fromTime)
                        .lt(WalletTransaction::getCreatedAt, toTime)
                        .and(wrapper -> wrapper
                                .like(WalletTransaction::getNote, "模型对话")
                                .or()
                                .like(WalletTransaction::getBizNo, "chat:")));
        for (WalletTransaction transaction : transactions) {
            String modelName = modelFilter != null ? modelFilter : extractModel(transaction.getNote());
            String key = keyOf(dimension, transaction.getUserId(), modelName, transaction.getCreatedAt());
            ReconciliationItemVO item = grouped.computeIfAbsent(key,
                    ignored -> newItem(key, nameOf(dimension, key)));
            addWallet(item, transaction);
            addWallet(total, transaction);
        }

        grouped.values().forEach(this::finish);
        finish(total);
        ReconciliationVO result = new ReconciliationVO();
        result.setStart(from);
        result.setEnd(to);
        result.setGroupBy(dimension);
        result.setTotal(total);
        result.setItems(new ArrayList<>(grouped.values()));
        return result;
    }

    private void addUsage(ReconciliationItemVO item, UsageRecord usage) {
        item.setUsageCount(item.getUsageCount() + 1);
        item.setPromptTokens(item.getPromptTokens() + value(usage.getInputTokens()));
        item.setCompletionTokens(item.getCompletionTokens() + value(usage.getOutputTokens()));
        item.setCachedTokens(item.getCachedTokens() + value(usage.getCachedTokens()));
        item.setCostAmount(MoneyUtil.normalizeOrZero(item.getCostAmount())
                .add(MoneyUtil.normalizeOrZero(usage.getCostAmount())));
        item.setChargeCredits(MoneyUtil.normalizeOrZero(item.getChargeCredits())
                .add(MoneyUtil.normalizeOrZero(usage.getChargeCredits())));
    }

    private void addWallet(ReconciliationItemVO item, WalletTransaction transaction) {
        item.setWalletConsume(MoneyUtil.normalizeOrZero(item.getWalletConsume())
                .add(MoneyUtil.normalizeOrZero(transaction.getAmount()).abs()));
    }

    private void finish(ReconciliationItemVO item) {
        item.setDifference(MoneyUtil.normalizeOrZero(item.getChargeCredits())
                .subtract(MoneyUtil.normalizeOrZero(item.getWalletConsume())));
    }

    private ReconciliationItemVO newItem(String key, String name) {
        ReconciliationItemVO item = new ReconciliationItemVO();
        item.setKey(key);
        item.setKeyName(name);
        item.setUsageCount(0);
        item.setPromptTokens(0);
        item.setCompletionTokens(0);
        item.setCachedTokens(0);
        item.setCostAmount(BigDecimal.ZERO);
        item.setChargeCredits(BigDecimal.ZERO);
        item.setWalletConsume(BigDecimal.ZERO);
        item.setDifference(BigDecimal.ZERO);
        return item;
    }

    private String keyOf(String dimension, Long userId, String model, LocalDateTime createdAt) {
        LocalDate day = createdAt == null ? null : createdAt.toLocalDate();
        return switch (dimension) {
            case "USER" -> userId == null ? "0" : String.valueOf(userId);
            case "DAY" -> day == null ? "UNKNOWN" : day.toString();
            default -> StringUtils.hasText(model) ? model : "UNKNOWN";
        };
    }

    private String nameOf(String dimension, String key) {
        return switch (dimension) {
            case "USER" -> "用户 " + key;
            default -> key;
        };
    }

    private String normalizeGroupBy(String groupBy) {
        if (!StringUtils.hasText(groupBy)) {
            return "MODEL";
        }
        String normalized = groupBy.trim().toUpperCase(Locale.ROOT);
        if (!"MODEL".equals(normalized) && !"USER".equals(normalized) && !"DAY".equals(normalized)) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        return normalized;
    }

    private String extractModel(String note) {
        if (!StringUtils.hasText(note)) {
            return "UNKNOWN";
        }
        int separator = note.indexOf('·');
        return separator >= 0 ? note.substring(separator + 1).trim() : "UNKNOWN";
    }

    private long value(Integer number) {
        return number == null ? 0L : number.longValue();
    }
}
