package com.lingxi.service;

import com.lingxi.dto.AdminCreditAdjustRequest;
import com.lingxi.vo.AdminCreditVO;

/**
 * 管理端积分服务。
 */
public interface AdminCreditService {

    /**
     * 分页查询全平台积分账户与流水，并返回概览统计。
     */
    AdminCreditVO summary(int page, int size, String keyword, String type);

    /**
     * 管理员增减用户积分，返回本次调整产生的流水。
     */
    AdminCreditVO.Transaction adjust(AdminCreditAdjustRequest request);
}
