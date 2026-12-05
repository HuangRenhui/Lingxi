package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

/**
 * 用量与钱包扣减对账结果。
 */
@Data
@Schema(description = "用量对账结果")
public class ReconciliationVO {

    private LocalDate start;

    private LocalDate end;

    /** MODEL / USER / DAY */
    private String groupBy;

    private ReconciliationItemVO total;

    private List<ReconciliationItemVO> items;
}
