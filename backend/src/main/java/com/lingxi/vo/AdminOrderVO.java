package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 管理端订单视图，在订单基础字段上补充下单用户信息。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "管理端订单")
public class AdminOrderVO extends OrderVO {

    private static final long serialVersionUID = 1L;

    /** 用户昵称，缺失时回退为用户名 */
    @Schema(description = "用户昵称")
    private String user;

    /** 用户登录名 */
    @Schema(description = "用户名")
    private String username;
}
