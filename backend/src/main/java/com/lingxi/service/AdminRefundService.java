package com.lingxi.service;

import com.lingxi.dto.RefundReviewRequest;
import com.lingxi.vo.RefundAdminListVO;
import com.lingxi.vo.RefundRequestVO;

/**
 * 管理端退款审核服务。
 */
public interface AdminRefundService {

    /**
     * 分页查询退款申请，并附带待处理数量与退款金额概览。
     */
    RefundAdminListVO list(int page, int size, String status, String keyword);

    /**
     * 查询退款申请详情。
     */
    RefundRequestVO get(Long id);

    /**
     * 审核退款申请：通过时扣回充值积分并推进订单状态，驳回时恢复订单状态。
     */
    RefundRequestVO review(Long id, RefundReviewRequest request);
}
