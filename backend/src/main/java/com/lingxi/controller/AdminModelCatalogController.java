package com.lingxi.controller;

import com.lingxi.common.Result;
import com.lingxi.dto.ModelCatalogSaveRequest;
import com.lingxi.service.ModelCatalogService;
import com.lingxi.vo.ModelCatalogVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端模型目录接口。
 */
@RestController
@RequestMapping("/admin/model-catalogs")
@RequiredArgsConstructor
@Tag(name = "41. 管理端模型目录")
public class AdminModelCatalogController {

    private final ModelCatalogService modelCatalogService;

    @GetMapping
    @Operation(summary = "模型目录分页列表")
    public Result<ModelCatalogVO.Paged> list(@RequestParam(defaultValue = "1") int page,
                                             @RequestParam(defaultValue = "20") int size,
                                             @RequestParam(required = false) String keyword,
                                             @RequestParam(required = false) String category,
                                             @RequestParam(required = false) Integer enabled) {
        return Result.success(modelCatalogService.list(page, size, keyword, category, enabled));
    }

    @GetMapping("/stats")
    @Operation(summary = "模型目录汇总统计")
    public Result<ModelCatalogVO.Stats> stats() {
        return Result.success(modelCatalogService.stats());
    }

    @GetMapping("/{id}")
    @Operation(summary = "模型目录详情")
    public Result<ModelCatalogVO> get(@PathVariable Long id) {
        return Result.success(modelCatalogService.get(id));
    }

    @PostMapping
    @Operation(summary = "新建模型")
    public Result<ModelCatalogVO> create(@Valid @RequestBody ModelCatalogSaveRequest request) {
        return Result.success(modelCatalogService.create(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "更新模型")
    public Result<ModelCatalogVO> update(@PathVariable Long id,
                                         @Valid @RequestBody ModelCatalogSaveRequest request) {
        return Result.success(modelCatalogService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除模型")
    public Result<Void> delete(@PathVariable Long id) {
        modelCatalogService.delete(id);
        return Result.success();
    }

    @PatchMapping("/{id}/enabled")
    @Operation(summary = "模型上下架")
    public Result<ModelCatalogVO> updateEnabled(@PathVariable Long id,
                                                @RequestParam boolean enabled) {
        return Result.success(modelCatalogService.updateEnabled(id, enabled));
    }
}
