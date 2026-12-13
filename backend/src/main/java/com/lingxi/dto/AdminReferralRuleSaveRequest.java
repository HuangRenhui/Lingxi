package com.lingxi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 管理端推荐规则保存请求。
 */
@Data
@Schema(description = "推荐规则保存请求")
public class AdminReferralRuleSaveRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 推荐计划是否启用 */
    private Boolean enabled;

    /** 邀请人奖励积分 */
    @DecimalMin(value = "0", message = "邀请人奖励不能小于 0")
    private BigDecimal inviterReward;

    /** 被邀请人奖励积分 */
    @DecimalMin(value = "0", message = "被邀请人奖励不能小于 0")
    private BigDecimal inviteeReward;

    /** 发放条件，一期只落库展示 */
    @Pattern(regexp = "^(REGISTER|FIRST_PAY)$", message = "发放条件仅支持 REGISTER / FIRST_PAY")
    private String condition;

    /** 邀请链接有效天数 */
    @Min(value = 1, message = "有效天数不能小于 1")
    @Max(value = 365, message = "有效天数不能大于 365")
    private Integer validDays;

    /** 单人最大邀请数 */
    @Min(value = 1, message = "邀请上限不能小于 1")
    @Max(value = 1000, message = "邀请上限不能大于 1000")
    private Integer maxInvites;

    /** 邀请链接域名 */
    @NotBlank(message = "邀请链接域名不能为空")
    @Size(max = 255, message = "邀请链接域名不能超过 255 字")
    private String linkDomain;

    /** 是否启用邀请海报 */
    private Boolean posterEnabled;

    /** 规则备注 */
    @Size(max = 255, message = "备注不能超过 255 字")
    private String remark;
}
