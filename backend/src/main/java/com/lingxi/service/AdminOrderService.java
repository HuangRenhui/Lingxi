package com.lingxi.service;

import com.lingxi.vo.AdminOrderListVO;

/**
 * 管理端订单查询服务。
 */
public interface AdminOrderService {

    /**
     * 分页查询全平台订单，并附带当前筛选条件下的概览统计。
     */
    AdminOrderListVO list(int page, int size, String status, String type, String payMethod, String keyword);
}
