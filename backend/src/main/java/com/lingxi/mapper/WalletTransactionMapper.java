package com.lingxi.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lingxi.entity.WalletTransaction;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 钱包流水 Mapper，基础数据操作由 MyBatis-Plus 提供。
 */
@Mapper
public interface WalletTransactionMapper extends BaseMapper<WalletTransaction> {

    /** 管理端本月积分收支汇总，按流水创建时间过滤。 */
    @Select("SELECT COALESCE(SUM(CASE WHEN amount > 0 THEN amount ELSE 0 END), 0) AS monthGained, "
            + "COALESCE(SUM(CASE WHEN amount < 0 THEN -amount ELSE 0 END), 0) AS monthConsumed "
            + "FROM wallet_transaction WHERE created_at >= #{monthStart}")
    Map<String, Object> selectMonthlySummary(@Param("monthStart") LocalDateTime monthStart);
}
