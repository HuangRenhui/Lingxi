package com.lingxi.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.lingxi.common.BusinessException;
import com.lingxi.common.MoneyUtil;
import com.lingxi.common.ResultCode;
import com.lingxi.dto.PaymentCallbackRequest;
import com.lingxi.entity.BizOrder;
import com.lingxi.entity.WalletAccount;
import com.lingxi.mapper.BizOrderMapper;
import com.lingxi.service.PaymentCallbackService;
import com.lingxi.service.ReferralService;
import com.lingxi.service.WalletService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * 支付回调实现：订单状态机与钱包变动在同一事务内完成。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentCallbackServiceImpl implements PaymentCallbackService {

    private static final String PAY_SUCCESS = "PAY_SUCCESS";
    private static final String REFUND_SUCCESS = "REFUND_SUCCESS";
    private static final Set<String> EVENTS = new HashSet<>(Arrays.asList(PAY_SUCCESS, REFUND_SUCCESS));
    private static final int MAX_NOTE_LENGTH = 255;

    private final BizOrderMapper orderMapper;
    private final WalletService walletService;
    private final ReferralService referralService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void handle(PaymentCallbackRequest request) {
        if (request == null
                || !StringUtils.hasText(request.getOrderNo())
                || !StringUtils.hasText(request.getEvent())
                || !EVENTS.contains(request.getEvent())
                || request.getAmount() == null
                || request.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        String orderNo = request.getOrderNo().trim();
        BizOrder order = orderMapper.selectOne(new LambdaQueryWrapper<BizOrder>()
                .eq(BizOrder::getOrderNo, orderNo)
                .last("LIMIT 1"));
        if (order == null) {
            throw new BusinessException(ResultCode.ORDER_NOT_FOUND);
        }
        if (request.getAmount().compareTo(order.getAmount()) != 0) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "回调金额与订单金额不一致");
        }
        if (PAY_SUCCESS.equals(request.getEvent())) {
            applyPayment(order, orderNo, request.getTransactionId());
        } else {
            applyRefund(order, orderNo, request.getTransactionId());
        }
    }

    private void applyPayment(BizOrder order, String orderNo, String transactionId) {
        String status = order.getStatus();
        // 已支付或已退款的订单不重复入账，回调重试直接返回成功
        if ("PAID".equals(status) || "REFUNDING".equals(status) || "REFUNDED".equals(status)) {
            return;
        }
        if (!"PENDING".equals(status)) {
            throw new BusinessException(ResultCode.ORDER_STATUS_INVALID);
        }
        boolean firstRecharge = false;
        if ("RECHARGE".equals(order.getType())) {
            // 当前订单尚未置 PAID，统计为 0 即首充；奖励幂等由邀请关系状态兜底
            Long paid = orderMapper.selectCount(new LambdaQueryWrapper<BizOrder>()
                    .eq(BizOrder::getUserId, order.getUserId())
                    .eq(BizOrder::getType, "RECHARGE")
                    .in(BizOrder::getStatus, "PAID", "REFUNDING", "REFUNDED"));
            firstRecharge = paid == null || paid == 0;
        }
        int affected = orderMapper.update(null, new LambdaUpdateWrapper<BizOrder>()
                .eq(BizOrder::getId, order.getId())
                .eq(BizOrder::getStatus, "PENDING")
                .set(BizOrder::getStatus, "PAID")
                .set(BizOrder::getPaidAt, LocalDateTime.now()));
        if (affected != 1) {
            throw new BusinessException(ResultCode.ORDER_STATUS_INVALID);
        }
        if ("RECHARGE".equals(order.getType())) {
            walletService.credit(order.getUserId(), order.getAmount(), "RECHARGE",
                    note("充值", orderNo, transactionId), "ORDER-" + orderNo);
            if (firstRecharge) {
                referralService.grantOnFirstPay(order.getUserId(), order.getAmount(), orderNo);
            }
        }
    }

    private void applyRefund(BizOrder order, String orderNo, String transactionId) {
        String status = order.getStatus();
        if ("REFUNDED".equals(status)) {
            return;
        }
        if (!"PAID".equals(status) && !"REFUNDING".equals(status)) {
            throw new BusinessException(ResultCode.ORDER_STATUS_INVALID);
        }
        if ("RECHARGE".equals(order.getType())) {
            // 账户余额不允许为负：先开户并加行锁，再做余额判断，
            // 避免「判断通过后、扣款前」被并发消费掉导致 debit 失败并回滚整个回调。
            walletService.ensureAccount(order.getUserId());
            WalletAccount locked = walletService.lockAccount(order.getUserId());
            BigDecimal balance = MoneyUtil.normalizeOrZero(locked.getBalance());
            if (balance.compareTo(order.getAmount()) < 0) {
                // 渠道已退款但用户已把积分消费掉：不能扣款、更不能把余额打成负数。
                // 订单转为「退款处理中」交人工核销，回调正常返回，避免渠道无限重试。
                orderMapper.update(null, new LambdaUpdateWrapper<BizOrder>()
                        .eq(BizOrder::getId, order.getId())
                        .in(BizOrder::getStatus, "PAID", "REFUNDING")
                        .set(BizOrder::getStatus, "REFUNDING"));
                log.error("退款回调余额不足，订单转人工核销: orderNo={}, amount={}, balance={}, userId={}",
                        orderNo, order.getAmount(), balance, order.getUserId());
                return;
            }
        }
        int affected = orderMapper.update(null, new LambdaUpdateWrapper<BizOrder>()
                .eq(BizOrder::getId, order.getId())
                .in(BizOrder::getStatus, "PAID", "REFUNDING")
                .set(BizOrder::getStatus, "REFUNDED"));
        if (affected != 1) {
            throw new BusinessException(ResultCode.ORDER_STATUS_INVALID);
        }
        if ("RECHARGE".equals(order.getType())) {
            // 余额已确认充足，debit 的条件更新不会失败；重复回调由 REFUND-业务号 幂等键挡住
            walletService.debit(order.getUserId(), order.getAmount(), "REFUND",
                    note("退款", orderNo, transactionId), "REFUND-" + orderNo);
        }
    }

    private String note(String prefix, String orderNo, String transactionId) {
        StringBuilder builder = new StringBuilder(prefix).append(' ').append(orderNo);
        if (StringUtils.hasText(transactionId)) {
            builder.append(" (").append(transactionId.trim()).append(')');
        }
        String value = builder.toString();
        return value.length() > MAX_NOTE_LENGTH ? value.substring(0, MAX_NOTE_LENGTH) : value;
    }
}
