package com.lingxi.service;

import com.lingxi.dto.BillingRuleCreateRequest;
import com.lingxi.entity.BillingRule;
import com.lingxi.vo.PageResult;
import com.lingxi.dto.BillingRuleUpdateRequest;
import com.lingxi.vo.BillingRuleVO;

import java.util.List;

/**
 * 管理端计费规则服务。
 */
public interface BillingRuleService {

    PageResult<BillingRuleVO> list(int page, int size, String keyword, String category, Integer enabled);

    BillingRuleVO get(Long id);

    BillingRuleVO create(BillingRuleCreateRequest request);

    BillingRuleVO update(Long id, BillingRuleUpdateRequest request);

    void delete(Long id);

    /**
     * 查询调用计费规则：优先精确匹配应用与模型，其次回退到 CHAT 通用规则。
     *
     * <p>供模型网关在服务端结算时调用，不做管理员权限校验。</p>
     */
    BillingRule findActiveRule(String target, String model);
}
