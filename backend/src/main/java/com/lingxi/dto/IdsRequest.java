package com.lingxi.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 批量操作请求：仅携带主键集合。
 *
 * <p>通知批量删除、产物批量更新/删除共用，减少逐条请求带来的往返。</p>
 */
@Data
public class IdsRequest {

    /** 单次最多 200 条：无上限会让 IN 列表过长，直接打爆 SQL 长度与堆内存。 */
    @NotEmpty(message = "ID 列表不能为空")
    @Size(max = 200, message = "单次最多操作 200 条")
    private List<Long> ids;
}
