-- 灵犀数据库升级脚本（MySQL 8.0，幂等，可重复执行）
-- 适用场景：已有数据库补齐新字段与索引；新库无需执行，schema.sql 已包含最终结构。
-- 执行前请先 USE <目标库>；DATABASE() 依赖当前连接库，未选库时条件判断会失效。
-- 本脚本不使用 DELIMITER/存储过程，可由 mysql 客户端或运维脚本直接执行；不删除业务数据。

SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 1. 作品默认状态改为待审核（仅当 status 列存在时执行）
-- ---------------------------------------------------------------------------
SET @lingxi_ddl = (
    SELECT IF(COUNT(*) = 0, 'SELECT 1',
        'ALTER TABLE artifact MODIFY COLUMN status VARCHAR(16) NOT NULL DEFAULT ''PENDING'' COMMENT ''PENDING / APPROVED / REJECTED''')
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'artifact'
      AND column_name = 'status'
);
PREPARE lingxi_upgrade_stmt FROM @lingxi_ddl;
EXECUTE lingxi_upgrade_stmt;
DEALLOCATE PREPARE lingxi_upgrade_stmt;

-- ---------------------------------------------------------------------------
-- 2. 计费规则唯一索引：先移除同名普通索引，再条件创建唯一索引
-- ---------------------------------------------------------------------------
SET @lingxi_ddl = (
    SELECT IF(COUNT(*) > 0 AND SUM(non_unique = 0) = 0,
        'ALTER TABLE billing_rule DROP INDEX uk_billing_rule_target',
        'SELECT 1')
    FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'billing_rule'
      AND index_name = 'uk_billing_rule_target'
);
PREPARE lingxi_upgrade_stmt FROM @lingxi_ddl;
EXECUTE lingxi_upgrade_stmt;
DEALLOCATE PREPARE lingxi_upgrade_stmt;

SET @lingxi_ddl = (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE billing_rule ADD UNIQUE KEY uk_billing_rule_target (target, model, deleted)',
        'SELECT 1')
    FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'billing_rule'
      AND index_name = 'uk_billing_rule_target'
      AND non_unique = 0
);
PREPARE lingxi_upgrade_stmt FROM @lingxi_ddl;
EXECUTE lingxi_upgrade_stmt;
DEALLOCATE PREPARE lingxi_upgrade_stmt;

-- ---------------------------------------------------------------------------
-- 3. 任务运行实例补触发方式字段（旧库已存在时不重复添加）
-- ---------------------------------------------------------------------------
SET @lingxi_ddl = (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE ai_task_run ADD COLUMN trigger_type VARCHAR(16) NOT NULL DEFAULT ''SCHEDULE'' COMMENT ''触发方式：SCHEDULE / MANUAL''',
        'SELECT 1')
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'ai_task_run'
      AND column_name = 'trigger_type'
);
PREPARE lingxi_upgrade_stmt FROM @lingxi_ddl;
EXECUTE lingxi_upgrade_stmt;
DEALLOCATE PREPARE lingxi_upgrade_stmt;

-- ---------------------------------------------------------------------------
-- 4. 任务补本机执行设备字段
-- ---------------------------------------------------------------------------
SET @lingxi_ddl = (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE ai_task ADD COLUMN device_id BIGINT DEFAULT NULL COMMENT ''本机执行绑定的设备 ID''',
        'SELECT 1')
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'ai_task'
      AND column_name = 'device_id'
);
PREPARE lingxi_upgrade_stmt FROM @lingxi_ddl;
EXECUTE lingxi_upgrade_stmt;
DEALLOCATE PREPARE lingxi_upgrade_stmt;
