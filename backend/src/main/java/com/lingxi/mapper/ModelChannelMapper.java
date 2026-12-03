package com.lingxi.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lingxi.entity.ModelChannel;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 模型渠道 Mapper。
 */
public interface ModelChannelMapper extends BaseMapper<ModelChannel> {

    /**
     * 查询指定模型当前可用的渠道。
     *
     * <p>注解 SQL 不走 MyBatis-Plus 的逻辑删除自动拼接，需显式过滤 deleted。</p>
     */
    @Select("SELECT * FROM model_channel WHERE model = #{model} AND enabled = 1 "
            + "AND health_status = 'HEALTHY' AND deleted = 0")
    List<ModelChannel> selectAvailableByModel(@Param("model") String model);

    /**
     * 管理端列出全部渠道，包含停用渠道，不包含已删除渠道。
     */
    @Select("SELECT * FROM model_channel WHERE deleted = 0 ORDER BY id DESC")
    List<ModelChannel> selectAllActive();
}
