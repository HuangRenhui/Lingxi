package com.lingxi.controller;

import com.lingxi.common.Result;
import com.lingxi.service.ReconciliationService;
import com.lingxi.vo.ReconciliationVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * 管理端对账接口。
 */
@RestController
@RequestMapping("/admin/reconciliation")
@Tag(name = "20. 对账")
public class AdminReconciliationController {

    private final ReconciliationService reconciliationService;

    public AdminReconciliationController(ReconciliationService reconciliationService) {
        this.reconciliationService = reconciliationService;
    }

    @GetMapping
    @Operation(summary = "用量与钱包扣减对账")
    public Result<ReconciliationVO> reconcile(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end,
            @RequestParam(required = false) String groupBy,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String model) {
        return Result.success(reconciliationService.reconcile(start, end, groupBy, userId, model));
    }
}
