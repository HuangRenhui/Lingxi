package com.lingxi.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingxi.common.BusinessException;
import com.lingxi.common.MoneyUtil;
import com.lingxi.common.ResultCode;
import com.lingxi.dto.RefundReviewRequest;
import com.lingxi.entity.BizOrder;
import com.lingxi.entity.RefundRequest;
import com.lingxi.entity.SysUser;
import com.lingxi.entity.WalletAccount;
import com.lingxi.mapper.BizOrderMapper;
import com.lingxi.mapper.RefundRequestMapper;
import com.lingxi.mapper.SysUserMapper;
import com.lingxi.service.AdminRefundService;
import com.lingxi.service.WalletService;
import com.lingxi.vo.RefundAdminListVO;
import com.lingxi.vo.RefundRequestVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 管理端退款审核实现。
 *
 * <p>审核状态与订单状态都用带条件更新收敛，避免重复点击或并发审核造成重复退款；
 * 充值订单的积分扣回沿用钱包幂等键，只有余额充足时才推进订单状态。</p>
 */
@Service
@RequiredArgsConstructor
public class AdminRefundServiceImpl implements AdminRefundService {

    /** 单页最大条数，与全局分页上限保持一致 */
    private static final int MAX_PAGE_SIZE = 100;

    /** 退款单状态全集，用于筛选参数校验 */
    private static final Set<String> STATUSES = new HashSet<>(Arrays.asList(
            "PENDING", "APPROVED", "REJECTED"));

    /** 钱包流水备注最大长度，与 wallet_transaction.note 对齐 */
    private static final int MAX_NOTE_LENGTH = 255;

    private final RefundRequestMapper refundMapper;
    private final BizOrderMapper orderMapper;
    private final SysUserMapper userMapper;
    private final WalletService walletService;

    @Override
    public RefundAdminListVO list(int page, int size, String status, String keyword) {
        long current = Math.max(1, page);
        long pageSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);

        String statusFilter = normalizeStatus(status);
        String likeKeyword = StringUtils.hasText(keyword) ? escapeLike(keyword.trim()) : null;
        LambdaQueryWrapper<RefundRequest> wrapper = new LambdaQueryWrapper<RefundRequest>()
                .eq(statusFilter != null, RefundRequest::getStatus, statusFilter)
                .and(likeKeyword != null, w -> w
                        .like(RefundRequest::getRefundNo, likeKeyword)
                        .or()
                        .like(RefundRequest::getOrderNo, likeKeyword)
                        .or()
                        .like(RefundRequest::getReason, likeKeyword))
                .orderByDesc(RefundRequest::getId);

        Page<RefundRequest> result = refundMapper.selectPage(new Page<>(current, pageSize), wrapper);
        RefundAdminListVO vo = new RefundAdminListVO();
        vo.setList(result.getRecords().stream().map(this::toVO).collect(Collectors.toList()));
        vo.setTotal(result.getTotal());
        vo.setPage(current);
        vo.setSize(pageSize);
        vo.setPending(refundMapper.selectCount(new LambdaQueryWrapper<RefundRequest>()
                .eq(RefundRequest::getStatus, "PENDING")));
        vo.setApprovedAmount(sum(refundMapper.selectList(new LambdaQueryWrapper<RefundRequest>()
                .select(RefundRequest::getAmount)
                .eq(RefundRequest::getStatus, "APPROVED"))
                .stream().map(RefundRequest::getAmount).collect(Collectors.toList())));
        vo.setPaidAmount(sum(orderMapper.selectList(new LambdaQueryWrapper<BizOrder>()
                .select(BizOrder::getAmount)
                .eq(BizOrder::getStatus, "PAID"))
                .stream().map(BizOrder::getAmount).collect(Collectors.toList())));
        return vo;
    }

    @Override
    public RefundRequestVO get(Long id) {
        return toVO(requireRefund(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RefundRequestVO review(Long id, RefundReviewRequest request) {
        String target = normalizeStatus(request.getStatus());
        if (!"APPROVED".equals(target) && !"REJECTED".equals(target)) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        String note = StringUtils.hasText(request.getNote()) ? request.getNote().trim() : null;
        if ("REJECTED".equals(target) && note == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "驳回退款必须填写原因");
        }

        RefundRequest refund = requireRefund(id);
        if (!"PENDING".equals(refund.getStatus())) {
            throw new BusinessException(ResultCode.REFUND_STATUS_INVALID);
        }
        BizOrder order = orderMapper.selectOne(new LambdaQueryWrapper<BizOrder>()
                .eq(BizOrder::getOrderNo, refund.getOrderNo())
                .last("LIMIT 1"));
        if (order == null || !order.getUserId().equals(refund.getUserId())) {
            throw new BusinessException(ResultCode.ORDER_NOT_FOUND);
        }

        if ("APPROVED".equals(target)) {
            boolean recharge = "RECHARGE".equals(order.getType());
            if (recharge) {
                // 先锁账户再判断余额：避免「判断通过后、扣款前」余额被并发消费掉
                walletService.ensureAccount(refund.getUserId());
                WalletAccount locked = walletService.lockAccount(refund.getUserId());
                if (MoneyUtil.normalizeOrZero(locked.getBalance()).compareTo(refund.getAmount()) < 0) {
                    throw new BusinessException(ResultCode.INSUFFICIENT_BALANCE);
                }
            }
            int affected = refundMapper.update(null, new LambdaUpdateWrapper<RefundRequest>()
                    .eq(RefundRequest::getId, id)
                    .eq(RefundRequest::getStatus, "PENDING")
                    .set(RefundRequest::getStatus, "APPROVED")
                    .set(RefundRequest::getHandledAt, LocalDateTime.now())
                    .set(RefundRequest::getHandleNote, note));
            if (affected != 1) {
                throw new BusinessException(ResultCode.REFUND_STATUS_INVALID);
            }
            int orderAffected = orderMapper.update(null, new LambdaUpdateWrapper<BizOrder>()
                    .eq(BizOrder::getId, order.getId())
                    .in(BizOrder::getStatus, "PAID", "REFUNDING")
                    .set(BizOrder::getStatus, "REFUNDED"));
            if (orderAffected != 1) {
                throw new BusinessException(ResultCode.ORDER_STATUS_INVALID);
            }
            if (recharge) {
                // 幂等键由退款单号保证：重复审核不会二次扣减用户余额
                walletService.debit(refund.getUserId(), refund.getAmount(), "REFUND",
                        note("退款 " + refund.getRefundNo(), note), "REFUND-" + refund.getRefundNo());
            }
        } else {
            int affected = refundMapper.update(null, new LambdaUpdateWrapper<RefundRequest>()
                    .eq(RefundRequest::getId, id)
                    .eq(RefundRequest::getStatus, "PENDING")
                    .set(RefundRequest::getStatus, "REJECTED")
                    .set(RefundRequest::getHandledAt, LocalDateTime.now())
                    .set(RefundRequest::getHandleNote, note));
            if (affected != 1) {
                throw new BusinessException(ResultCode.REFUND_STATUS_INVALID);
            }
            // 驳回只需把退款中的订单恢复为已支付；订单已回到 PAID 时无需额外处理
            orderMapper.update(null, new LambdaUpdateWrapper<BizOrder>()
                    .eq(BizOrder::getId, order.getId())
                    .eq(BizOrder::getStatus, "REFUNDING")
                    .set(BizOrder::getStatus, "PAID"));
        }
        return toVO(refundMapper.selectById(id));
    }

    /**
     * 查询退款单，不存在时返回业务错误。
     */
    private RefundRequest requireRefund(Long id) {
        RefundRequest refund = refundMapper.selectById(id);
        if (refund == null) {
            throw new BusinessException(ResultCode.REFUND_NOT_FOUND);
        }
        return refund;
    }

    /**
     * 状态归一化：非法枚举一律返回参数错误。
     */
    private String normalizeStatus(String value) {
        if (!StringUtils.hasText(value)) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!STATUSES.contains(normalized)) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        return normalized;
    }

    /**
     * 转义 LIKE 通配符，避免筛选条件退化为全表匹配。
     */
    private String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    /**
     * 金额求和，空集合返回零。
     */
    private BigDecimal sum(List<BigDecimal> amounts) {
        return amounts.stream()
                .filter(amount -> amount != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * 组装钱包流水备注，超长截断以免违反字段长度约束。
     */
    private String note(String prefix, String detail) {
        String value = detail == null ? prefix : prefix + " · " + detail;
        return value.length() > MAX_NOTE_LENGTH ? value.substring(0, MAX_NOTE_LENGTH) : value;
    }

    /**
     * 实体转视图，回填申请用户的展示信息。
     */
    private RefundRequestVO toVO(RefundRequest refund) {
        RefundRequestVO vo = new RefundRequestVO();
        vo.setId(refund.getId());
        vo.setRefundNo(refund.getRefundNo());
        vo.setOrderNo(refund.getOrderNo());
        vo.setUserId(refund.getUserId());
        vo.setAmount(refund.getAmount());
        vo.setType(refund.getType());
        vo.setReason(refund.getReason());
        vo.setStatus(refund.getStatus());
        vo.setAppliedAt(refund.getAppliedAt());
        vo.setHandledAt(refund.getHandledAt());
        vo.setNote(refund.getHandleNote());
        SysUser user = userMapper.selectById(refund.getUserId());
        if (user != null) {
            vo.setUsername(user.getUsername());
            vo.setNickname(user.getNickname());
        }
        return vo;
    }
}
