package com.lingxi.service;

import com.lingxi.dto.AdminReferralRuleSaveRequest;
import com.lingxi.vo.AdminReferralVO;

/**
 * 管理端推荐管理服务。
 */
public interface AdminReferralService {

    /** 分页查询推荐记录、统计与规则。 */
    AdminReferralVO summary(int page, int size, String status, String keyword);

    /** 手动发放邀请人奖励，重复调用不会重复入账。 */
    AdminReferralVO.Record grant(Long id);

    /** 作废待发放的推荐记录。 */
    AdminReferralVO.Record voidRecord(Long id);

    /** 保存推荐规则。 */
    AdminReferralVO.Rule saveRules(AdminReferralRuleSaveRequest request);
}
