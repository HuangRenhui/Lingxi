package com.lingxi.controller;

import com.lingxi.common.Result;
import com.lingxi.dto.TaskDispatchRequest;
import com.lingxi.service.impl.DevicePairService;
import com.lingxi.vo.DevicePairTokenVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 设备配对与任务下发接口。
 */
@RestController
@RequestMapping("/device-pair")
@RequiredArgsConstructor
@Tag(name = "28. 设备配对与下发")
public class DevicePairController {

    private final DevicePairService devicePairService;

    @PostMapping("/{deviceId}/token")
    @Operation(summary = "领取设备配对令牌")
    public Result<DevicePairTokenVO> issue(@PathVariable Long deviceId) {
        return Result.success(devicePairService.issue(deviceId));
    }

    @PostMapping("/{deviceId}/dispatch")
    @Operation(summary = "向设备下发任务文本")
    public Result<Boolean> dispatch(@PathVariable Long deviceId,
                                    @Valid @RequestBody TaskDispatchRequest request) {
        return Result.success(devicePairService.dispatchFromUser(deviceId, request.getMessage()));
    }
}
