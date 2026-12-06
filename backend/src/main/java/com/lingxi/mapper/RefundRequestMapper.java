package com.lingxi.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lingxi.entity.RefundRequest;
import org.apache.ibatis.annotations.Mapper;

/**
 * 退款申请单 Mapper，基础数据操作由 MyBatis-Plus 提供。
 */
@Mapper
public interface RefundRequestMapper extends BaseMapper<RefundRequest> {
}
