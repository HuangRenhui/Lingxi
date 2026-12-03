package com.lingxi.controller;

import com.lingxi.common.Result;
import com.lingxi.service.ModelChannelService;
import com.lingxi.vo.ModelOptionVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 用户端可选模型目录。
 */
@RestController
@RequestMapping("/models")
@RequiredArgsConstructor
@Tag(name = "24. 模型网关")
public class ModelCatalogController {

    private final ModelChannelService modelChannelService;

    @GetMapping
    @Operation(summary = "可用模型列表")
    public Result<List<ModelOptionVO>> list() {
        return Result.success(modelChannelService.listAvailableModels());
    }
}
