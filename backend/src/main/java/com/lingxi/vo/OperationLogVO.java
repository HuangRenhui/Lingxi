package com.lingxi.vo;

import com.lingxi.entity.OperationLog;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;

/**
 * 管理端操作日志视图。
 */
@Data
@Schema(description = "管理端操作日志")
public class OperationLogVO {

    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private Long id;

    private String createdAt;

    private String operator;

    private String module;

    private String action;

    private String target;

    private String ip;

    private String result;

    private String detail;

    private Integer durationMs;

    @Data
    @Schema(description = "操作日志汇总统计")
    public static class Stats {
        private long today;
        private long failed;
        private long operators;
        private long modules;
        private List<String> moduleOptions = Collections.emptyList();
    }

    public static OperationLogVO from(OperationLog row) {
        OperationLogVO vo = new OperationLogVO();
        vo.setId(row.getId());
        vo.setCreatedAt(row.getCreatedAt() == null ? "" : row.getCreatedAt().format(TIME_FORMATTER));
        vo.setOperator(row.getOperator());
        vo.setModule(row.getModule());
        vo.setAction(row.getAction());
        vo.setTarget(row.getTarget());
        vo.setIp(row.getIp());
        vo.setResult(row.getResult());
        vo.setDetail(row.getDetail());
        vo.setDurationMs(row.getDurationMs());
        return vo;
    }
}
