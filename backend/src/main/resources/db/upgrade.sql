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

-- ---------------------------------------------------------------------------
-- 5. 新增支付渠道配置表与初始渠道（已有表时仅补种子数据）
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS provider_channel (
    id           BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    code         VARCHAR(32)    NOT NULL COMMENT '渠道标识，与 biz_order.pay_method 对应',
    name         VARCHAR(64)    NOT NULL COMMENT '渠道名称',
    letter       VARCHAR(8)     NOT NULL DEFAULT '' COMMENT '列表徽标文字',
    color        VARCHAR(16)    NOT NULL DEFAULT '#3b82f6' COMMENT '列表徽标颜色',
    enabled      TINYINT        NOT NULL DEFAULT 0 COMMENT '启用：1 是 / 0 否',
    mode         VARCHAR(16)    NOT NULL DEFAULT 'PROD' COMMENT '支付环境：PROD / SANDBOX',
    merchant_id  VARCHAR(64)    NOT NULL DEFAULT '' COMMENT '商户号',
    fee_rate     DECIMAL(6, 3)  NOT NULL DEFAULT 0 COMMENT '费率（%）',
    settle_cycle VARCHAR(16)    NOT NULL DEFAULT 'T+1' COMMENT '结算周期',
    callback_url VARCHAR(255)   NOT NULL DEFAULT '' COMMENT '支付回调地址',
    created_at   DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at   DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted      TINYINT        NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_provider_channel_code (code, deleted),
    KEY idx_provider_channel_enabled (enabled, deleted)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '支付渠道配置';

INSERT IGNORE INTO provider_channel (id, code, name, letter, color, enabled, mode,
                                     merchant_id, fee_rate, settle_cycle, callback_url, deleted)
VALUES (1, 'ALIPAY', '支付宝', '支', '#1677ff', 1, 'PROD',
        '2088121044820915', 0.600, 'T+1', 'https://api.lingxi.local/pay/alipay/notify', 0),
       (2, 'WECHAT', '微信支付', '微', '#07c160', 1, 'PROD',
        '1628402931', 0.600, 'T+1', 'https://api.lingxi.local/pay/wechat/notify', 0),
       (3, 'UNIONPAY', '银联云闪付', '银', '#e22018', 1, 'PROD',
        '898110248160221', 0.500, 'T+1', 'https://api.lingxi.local/pay/unionpay/notify', 0),
       (4, 'STRIPE', 'Stripe', 'S', '#635bff', 1, 'PROD',
        'acct_1Q8xLingxiDemo', 2.900, 'T+3', 'https://api.lingxi.local/pay/stripe/webhook', 0),
       (5, 'PAYPAL', 'PayPal', 'P', '#003087', 0, 'SANDBOX',
        'LINGXI-DEMO-8891', 3.400, 'T+3', 'https://api.lingxi.local/pay/paypal/notify', 0),
       (6, 'APPLEPAY', 'Apple Pay', 'A', '#a3a3a3', 1, 'PROD',
        'merchant.ai.lingxi.web', 0.600, 'T+1', 'https://api.lingxi.local/pay/apple/notify', 0),
       (7, 'REDEEM', '兑换码', '兑', '#f59e0b', 1, 'PROD',
        '—', 0.000, '即时到账', '—', 0),
       (8, 'BANK_TRANSFER', '银行转账', '银', '#10b981', 0, 'SANDBOX',
        '—', 0.000, 'T+7', '—', 0);

-- ---------------------------------------------------------------------------
-- 6. 新增系统设置表与默认配置
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS system_setting (
    id            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    setting_key   VARCHAR(64)   NOT NULL COMMENT '设置键',
    setting_value VARCHAR(500)  NOT NULL DEFAULT '' COMMENT '设置值，字符串统一保存',
    category      VARCHAR(32)   NOT NULL DEFAULT 'GENERAL' COMMENT '分类：GENERAL / REGISTRATION / RUNTIME',
    description   VARCHAR(255)  NOT NULL DEFAULT '' COMMENT '设置说明',
    updated_by    VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '最后更新人',
    created_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted       TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_system_setting_key (setting_key, deleted),
    KEY idx_system_setting_category (category, deleted)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '系统设置';

INSERT IGNORE INTO system_setting (setting_key, setting_value, category, description, updated_by, deleted)
VALUES ('siteName', '灵犀', 'GENERAL', '站点名称', 'system', 0),
       ('supportEmail', 'support@lingxi.local', 'GENERAL', '客服邮箱', 'system', 0),
       ('announcement', '欢迎使用灵犀管理后台，当前数据为本地演示数据。', 'GENERAL', '站点公告', 'system', 0),
       ('allowRegister', 'true', 'REGISTRATION', '是否允许新用户注册', 'system', 0),
       ('defaultCredits', '2', 'REGISTRATION', '新用户赠送积分', 'system', 0),
       ('maxRounds', '50', 'REGISTRATION', '默认任务最大轮次', 'system', 0),
       ('defaultTimezone', 'Asia/Shanghai', 'REGISTRATION', '默认时区', 'system', 0),
       ('maxConcurrent', '3', 'RUNTIME', '单用户并发任务上限', 'system', 0),
       ('maintenance', 'false', 'RUNTIME', '维护模式', 'system', 0);

-- ---------------------------------------------------------------------------
-- 7. 模型渠道配置字段与用量渠道时间索引（已有列/索引时跳过）
-- ---------------------------------------------------------------------------
SET @lingxi_ddl = (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE model_channel ADD COLUMN rpm INT NOT NULL DEFAULT 300 COMMENT ''每分钟请求数配置，一期仅保存与展示''',
        'SELECT 1')
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'model_channel'
      AND column_name = 'rpm'
);
PREPARE lingxi_upgrade_stmt FROM @lingxi_ddl;
EXECUTE lingxi_upgrade_stmt;
DEALLOCATE PREPARE lingxi_upgrade_stmt;

SET @lingxi_ddl = (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE model_channel ADD COLUMN concurrency INT NOT NULL DEFAULT 20 COMMENT ''最大并发配置，一期仅保存与展示''',
        'SELECT 1')
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'model_channel'
      AND column_name = 'concurrency'
);
PREPARE lingxi_upgrade_stmt FROM @lingxi_ddl;
EXECUTE lingxi_upgrade_stmt;
DEALLOCATE PREPARE lingxi_upgrade_stmt;

SET @lingxi_ddl = (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE model_channel ADD COLUMN retries INT NOT NULL DEFAULT 2 COMMENT ''失败重试配置，一期仅保存与展示''',
        'SELECT 1')
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'model_channel'
      AND column_name = 'retries'
);
PREPARE lingxi_upgrade_stmt FROM @lingxi_ddl;
EXECUTE lingxi_upgrade_stmt;
DEALLOCATE PREPARE lingxi_upgrade_stmt;

SET @lingxi_ddl = (
    SELECT IF(COUNT(*) = 0,
        'CREATE INDEX idx_usage_record_channel_time ON usage_record (channel_id, created_at)',
        'SELECT 1')
    FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'usage_record'
      AND index_name = 'idx_usage_record_channel_time'
);
PREPARE lingxi_upgrade_stmt FROM @lingxi_ddl;
EXECUTE lingxi_upgrade_stmt;
DEALLOCATE PREPARE lingxi_upgrade_stmt;
