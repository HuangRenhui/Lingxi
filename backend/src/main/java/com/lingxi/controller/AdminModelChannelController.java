package com.lingxi.controller;

import com.lingxi.common.Result;
import com.lingxi.dto.ModelChannelCreateRequest;
import com.lingxi.dto.ModelChannelUpdateRequest;
import com.lingxi.service.ModelChannelService;
import com.lingxi.vo.ModelChannelVO;
import com.lingxi.vo.PageResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端模型渠道配置接口。
 */
@RestController
@RequestMapping("/admin/model-channels")
@RequiredArgsConstructor
@Tag(name = "23. 模型渠道配置")
public class AdminModelChannelController {

    private final ModelChannelService modelChannelService;

    @GetMapping
    @Operation(summary = "模型渠道列表")
    public Result<PageResult<ModelChannelVO>> list(@RequestParam(defaultValue = "1") int page,
                                                   @RequestParam(defaultValue = "20") int size,
                                                   @RequestParam(required = false) String keyword,
                                                   @RequestParam(required = false) Integer enabled) {
        return Result.success(modelChannelService.list(page, size, keyword, enabled));
    }

    @GetMapping("/stats")
    @Operation(summary = "模型渠道运营指标")
    public Result<java.util.List<ModelChannelVO.Stats>> stats() {
        return Result.success(modelChannelService.stats());
    }

    @GetMapping("/{id}")
    @Operation(summary = "模型渠道详情")
    public Result<ModelChannelVO> get(@PathVariable Long id) {
        return Result.success(modelChannelService.get(id));
    }

    @PostMapping
    @Operation(summary = "新建模型渠道")
    public Result<ModelChannelVO> create(@Valid @RequestBody ModelChannelCreateRequest request) {
        return Result.success(modelChannelService.create(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "更新模型渠道")
    public Result<ModelChannelVO> update(@PathVariable Long id,
                                         @Valid @RequestBody ModelChannelUpdateRequest request) {
        return Result.success(modelChannelService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除模型渠道")
    public Result<Void> delete(@PathVariable Long id) {
        modelChannelService.delete(id);
        return Result.success();
    }
}
