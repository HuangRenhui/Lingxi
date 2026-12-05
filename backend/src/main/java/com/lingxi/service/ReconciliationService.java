package com.lingxi.service;

import com.lingxi.vo.ReconciliationVO;

import java.time.LocalDate;

/**
 * 用量收费与钱包扣减对账。
 */
public interface ReconciliationService {

    ReconciliationVO reconcile(LocalDate start, LocalDate end,
                               String groupBy, Long userId, String model);
}
