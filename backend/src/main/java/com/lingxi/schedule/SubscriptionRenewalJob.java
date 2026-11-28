package com.lingxi.schedule;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.lingxi.common.BusinessException;
import com.lingxi.common.MoneyUtil;
import com.lingxi.common.OrderNoGenerator;
import com.lingxi.entity.BizOrder;
import com.lingxi.entity.SubscriptionPlan;
import com.lingxi.entity.UserSubscription;
import com.lingxi.mapper.BizOrderMapper;
import com.lingxi.mapper.SubscriptionPlanMapper;
import com.lingxi.mapper.UserSubscriptionMapper;
import com.lingxi.service.WalletService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 到期订阅自动续费任务。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "lingxi.scheduler", name = "enabled", havingValue = "true")
public class SubscriptionRenewalJob {

    private static final int BATCH_SIZE = 50;

    private final UserSubscriptionMapper userSubscriptionMapper;
    private final SubscriptionPlanMapper subscriptionPlanMapper;
    private final BizOrderMapper orderMapper;
    private final WalletService walletService;
    private final PlatformTransactionManager transactionManager;

    @Scheduled(fixedDelayString = "${lingxi.scheduler.renew-poll-ms:300000}",
            initialDelayString = "${lingxi.scheduler.initial-delay-ms:60000}")
    public void renewDueSubscriptions() {
        LocalDateTime now = LocalDateTime.now();
        List<UserSubscription> due = userSubscriptionMapper.selectList(new LambdaQueryWrapper<UserSubscription>()
                .eq(UserSubscription::getStatus, "ACTIVE")
                .eq(UserSubscription::getAutoRenew, 1)
                .isNotNull(UserSubscription::getExpiresAt)
                .le(UserSubscription::getExpiresAt, now)
                .orderByAsc(UserSubscription::getExpiresAt)
                .last("LIMIT " + BATCH_SIZE));
        for (UserSubscription subscription : due) {
            try {
                // 每条订阅独立事务：单条失败不会让整批回滚
                new TransactionTemplate(transactionManager)
                        .executeWithoutResult(status -> renewOne(subscription, now));
            } catch (BusinessException ex) {
                // 余额不足、并发续费等可恢复失败：保留 ACTIVE，下轮再试。
                // 绝不能在这里 expire——否则用户余额一时不足或并发手动续费成功，
                // 订阅会被直接置为 EXPIRED，等于付费权益丢失。
                log.warn("订阅自动续费暂缓, subscriptionId={}, reason={}",
                        subscription.getId(), ex.getMessage());
            } catch (Exception ex) {
                // 非预期异常同样保留订阅状态，等人工排查；仅记录完整堆栈。
                log.error("订阅自动续费异常, subscriptionId={}", subscription.getId(), ex);
            }
        }
    }

    private void renewOne(UserSubscription subscription, LocalDateTime now) {
        Long userId = subscription.getUserId();
        walletService.ensureAccount(userId);
        // 钱包行锁作为用户级互斥锁，避免与手动续费并发扣费
        walletService.lockAccount(userId);

        UserSubscription fresh = userSubscriptionMapper.selectById(subscription.getId());
        if (fresh == null || !"ACTIVE".equals(fresh.getStatus())
                || fresh.getExpiresAt() == null || fresh.getExpiresAt().isAfter(now)) {
            return;
        }
        SubscriptionPlan plan = subscriptionPlanMapper.selectOne(new LambdaQueryWrapper<SubscriptionPlan>()
                .eq(SubscriptionPlan::getPlanKey, fresh.getPlanKey())
                .last("LIMIT 1"));
        if (plan == null || plan.getEnabled() == null || plan.getEnabled() != 1) {
            expire(fresh.getId());
            return;
        }
        String cycle = fresh.getCycle();
        BigDecimal price = MoneyUtil.normalizeOrZero(
                "YEARLY".equals(cycle) ? plan.getYearlyPrice() : plan.getMonthlyPrice());
        if (price.compareTo(BigDecimal.ZERO) > 0) {
            charge(fresh, plan, cycle, price, now);
        }

        LocalDateTime nextExpires = "YEARLY".equals(cycle) ? now.plusYears(1) : now.plusMonths(1);
        int affected = userSubscriptionMapper.update(null, new LambdaUpdateWrapper<UserSubscription>()
                .eq(UserSubscription::getId, fresh.getId())
                .eq(UserSubscription::getStatus, "ACTIVE")
                .eq(UserSubscription::getExpiresAt, fresh.getExpiresAt())
                .set(UserSubscription::getStartedAt, now)
                .set(UserSubscription::getExpiresAt, nextExpires)
                .set(UserSubscription::getCreditsPerMonth,
                        plan.getCreditsPerMonth() == null ? 0 : plan.getCreditsPerMonth())
                .set(UserSubscription::getCreditsUsed, 0)
                .set(UserSubscription::getUpdatedAt, now));
        if (affected == 0) {
            throw new IllegalStateException("订阅已被其他请求续费，放弃本次扣费");
        }
    }

    private void charge(UserSubscription subscription, SubscriptionPlan plan, String cycle,
                        BigDecimal price, LocalDateTime now) {
        String orderNo = OrderNoGenerator.next();
        BizOrder order = new BizOrder();
        order.setOrderNo(orderNo);
        order.setUserId(subscription.getUserId());
        order.setDescription("自动续费 " + plan.getName() + " · " + ("YEARLY".equals(cycle) ? "年付" : "月付"));
        order.setType("SUBSCRIPTION");
        order.setAmount(price);
        order.setPayMethod("CREDITS");
        order.setStatus("PENDING");
        orderMapper.insert(order);
        walletService.debit(subscription.getUserId(), price, "CONSUME",
                "自动续费 " + plan.getName(), "ORDER-" + orderNo);
        orderMapper.update(null, new LambdaUpdateWrapper<BizOrder>()
                .eq(BizOrder::getId, order.getId())
                .eq(BizOrder::getStatus, "PENDING")
                .set(BizOrder::getStatus, "PAID")
                .set(BizOrder::getPaidAt, now));
    }

    private void expire(Long subscriptionId) {
        userSubscriptionMapper.update(null, new LambdaUpdateWrapper<UserSubscription>()
                .eq(UserSubscription::getId, subscriptionId)
                .eq(UserSubscription::getStatus, "ACTIVE")
                .set(UserSubscription::getStatus, "EXPIRED")
                .set(UserSubscription::getActiveFlag, null));
    }
}
