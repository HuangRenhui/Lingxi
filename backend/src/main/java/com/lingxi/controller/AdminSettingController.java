package com.lingxi.controller;

import com.lingxi.common.Result;
import com.lingxi.dto.SystemSettingSaveRequest;
import com.lingxi.service.SystemSettingService;
import com.lingxi.vo.SystemSettingVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端系统设置接口。
 */
@RestController
@RequestMapping("/admin/settings")
@RequiredArgsConstructor
@Tag(name = "36. 管理端系统设置")
public class AdminSettingController {

    private final SystemSettingService systemSettingService;

    /**
     * 读取系统设置。
     */
    @GetMapping
    @Operation(summary = "系统设置详情")
    public Result<SystemSettingVO> get() {
        return Result.success(systemSettingService.get());
    }

    /**
     * 保存系统设置。
     */
    @PutMapping
    @Operation(summary = "保存系统设置")
    public Result<SystemSettingVO> save(@Valid @RequestBody SystemSettingSaveRequest request) {
        return Result.success(systemSettingService.save(request));
    }
}
