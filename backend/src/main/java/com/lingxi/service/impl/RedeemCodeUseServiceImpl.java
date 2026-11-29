package com.lingxi.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.lingxi.common.BusinessException;
import com.lingxi.common.ResultCode;
import com.lingxi.dto.RedeemCodeUseRequest;
import com.lingxi.entity.RedeemCode;
import com.lingxi.mapper.RedeemCodeMapper;
import com.lingxi.security.SecurityUtils;
import com.lingxi.service.RedeemCodeUseService;
import com.lingxi.service.WalletService;
import com.lingxi.vo.WalletAccountVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class RedeemCodeUseServiceImpl implements RedeemCodeUseService {

    private final RedeemCodeMapper redeemCodeMapper;
    private final WalletService walletService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public WalletAccountVO use(RedeemCodeUseRequest request) {
        Long userId = SecurityUtils.getUserId();
        String code = StringUtils.hasText(request.getCode())
                ? request.getCode().trim().toUpperCase(Locale.ROOT)
                : "";
        if (code.isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }

        RedeemCode redeemCode = redeemCodeMapper.selectOne(new LambdaQueryWrapper<RedeemCode>()
                .eq(RedeemCode::getCode, code)
                .last("LIMIT 1"));
        if (redeemCode == null || (redeemCode.getDeleted() != null && redeemCode.getDeleted() == 1)) {
            throw new BusinessException(ResultCode.REDEEM_CODE_NOT_FOUND);
        }
        if (!"UNUSED".equals(redeemCode.getStatus())) {
            throw new BusinessException(ResultCode.REDEEM_CODE_ALREADY_USED);
        }
        if (redeemCode.getExpiresAt() != null && redeemCode.getExpiresAt().isBefore(LocalDate.now())) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "兑换码已过期");
        }

        // 条件更新占位：并发下只有一个请求能把 UNUSED 改成 USED
        RedeemCode patch = new RedeemCode();
        patch.setStatus("USED");
        patch.setUsedBy(userId);
        patch.setUsedAt(LocalDateTime.now());
        int affected = redeemCodeMapper.update(patch, new LambdaUpdateWrapper<RedeemCode>()
                .eq(RedeemCode::getId, redeemCode.getId())
                .eq(RedeemCode::getStatus, "UNUSED"));
        if (affected != 1) {
            throw new BusinessException(ResultCode.REDEEM_CODE_ALREADY_USED);
        }

        // 入账与核销在同一事务；bizNo 唯一索引保证重试不会重复加钱
        walletService.ensureAccount(userId);
        walletService.credit(userId, redeemCode.getAmount(), "REWARD",
                "兑换码 " + code, "REDEEM-" + redeemCode.getId());
        return walletService.getAccount();
    }
}
