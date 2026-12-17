package com.lingxi.controller;

import com.lingxi.common.Result;
import com.lingxi.service.ModelCatalogService;
import com.lingxi.vo.ModelCatalogVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 用户端模型目录（后台上架项）。
 */
@RestController
@RequestMapping("/model-catalog")
@RequiredArgsConstructor
@Tag(name = "42. 用户端模型目录")
public class UserModelCatalogController {

    private final ModelCatalogService modelCatalogService;

    @GetMapping
    @Operation(summary = "已上架模型目录，可按应用 key 过滤")
    public Result<List<ModelCatalogVO>> list(@RequestParam(required = false) String appKey) {
        return Result.success(modelCatalogService.listEnabledByApp(appKey));
    }
}
