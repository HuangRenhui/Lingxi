package com.lingxi.controller;

import com.lingxi.common.Result;
import com.lingxi.dto.ApplicationSwitchSaveRequest;
import com.lingxi.service.ApplicationSwitchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 管理端应用与工具开关接口。
 */
@RestController
@RequestMapping("/admin/application-switches")
@RequiredArgsConstructor
@Tag(name = "42. 管理端应用开关")
public class AdminApplicationSwitchController {

    private final ApplicationSwitchService applicationSwitchService;

    @GetMapping
    @Operation(summary = "应用开关列表")
    public Result<Map<String, Boolean>> list() {
        return Result.success(applicationSwitchService.list());
    }

    @PutMapping
    @Operation(summary = "更新应用开关")
    public Result<Void> save(@Valid @RequestBody ApplicationSwitchSaveRequest request) {
        applicationSwitchService.save(request);
        return Result.success();
    }
}
