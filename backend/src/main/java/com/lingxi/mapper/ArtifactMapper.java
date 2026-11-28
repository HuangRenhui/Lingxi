package com.lingxi.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lingxi.entity.Artifact;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 产物 Mapper，基础数据操作由 MyBatis-Plus 提供。
 */
@Mapper
public interface ArtifactMapper extends BaseMapper<Artifact> {

    /**
     * 物理删除单条，绕过 {@code @TableLogic}，真正移除数据库行。
     *
     * <p>仅用于用户主动「彻底删除」：调用前必须已完成存在性与归属校验。</p>
     */
    @Delete("DELETE FROM artifact WHERE id = #{id}")
    int physicalDeleteById(@Param("id") Long id);

    /** 物理批量删除，语义同 {@link #physicalDeleteById(Long)}。 */
    @Delete("<script>"
            + "DELETE FROM artifact WHERE id IN "
            + "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "</script>")
    int physicalDeleteByIds(@Param("ids") List<Long> ids);
}
