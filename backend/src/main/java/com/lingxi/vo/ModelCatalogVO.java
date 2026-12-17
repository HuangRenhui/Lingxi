package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

/**
 * 模型目录视图。管理端与用户端共用，用户端只返回上架项。
 */
@Data
@Schema(description = "模型目录")
public class ModelCatalogVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private String modelKey;
    private String name;
    private String appKey;
    private String vendor;
    private String provider;
    private String category;
    private List<String> capabilities;
    private String unit;
    private BigDecimal price;
    private BigDecimal multiplier;
    private String context;
    private BigDecimal defaultTemp;
    private Integer maxOutput;
    private Integer sort;
    private String description;
    private Boolean recommended;
    private Boolean enabled;
    private String updatedAt;

    /** 管理端汇总统计。 */
    @Data
    @Schema(description = "模型目录统计")
    public static class Stats implements Serializable {
        private long total;
        private long enabled;
        private long recommended;
        private long providers;
    }

    /** 管理端分页结果。 */
    @Data
    @Schema(description = "模型目录分页")
    public static class Paged implements Serializable {
        private List<ModelCatalogVO> list = Collections.emptyList();
        private long total;
        private int page;
        private int size;
    }
}
