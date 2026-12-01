package com.lingxi.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lingxi.entity.UsageRecord;
import org.apache.ibatis.annotations.Mapper;

/**
 * 用量记录 Mapper，基础数据操作由 MyBatis-Plus 提供。
 */
@Mapper
public interface UsageRecordMapper extends BaseMapper<UsageRecord> {
}
