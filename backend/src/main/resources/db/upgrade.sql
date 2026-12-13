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

-- ---------------------------------------------------------------------------
-- 8. 新增邀请关系与推荐规则表（已有表时仅补默认数据）
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS referral_relation (
    id              BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    inviter_user_id BIGINT         NOT NULL COMMENT '邀请人用户 ID',
    invitee_user_id BIGINT         NOT NULL COMMENT '被邀请人用户 ID',
    channel         VARCHAR(32)    NOT NULL DEFAULT '邀请链接' COMMENT '邀请渠道',
    status          VARCHAR(16)    NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / GRANTED / VOID',
    reward          DECIMAL(18, 6) NOT NULL DEFAULT 0 COMMENT '邀请人奖励积分',
    paid_amount     DECIMAL(18, 6) NOT NULL DEFAULT 0 COMMENT '被邀请人首充金额',
    paid_out        TINYINT        NOT NULL DEFAULT 0 COMMENT '邀请人奖励是否已提现：0 否 / 1 是',
    biz_no          VARCHAR(64)             DEFAULT NULL COMMENT '钱包流水幂等键：REFERRAL-<关系ID>',
    registered_at   DATETIME                DEFAULT NULL COMMENT '被邀请人注册时间',
    granted_at      DATETIME                DEFAULT NULL COMMENT '奖励发放时间',
    note            VARCHAR(255)   NOT NULL DEFAULT '' COMMENT '备注',
    created_at      DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at      DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted         TINYINT        NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_referral_relation_biz_no (biz_no),
    KEY idx_referral_relation_status (status, deleted, id),
    KEY idx_referral_relation_inviter (inviter_user_id, deleted, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '邀请关系与奖励发放';

CREATE TABLE IF NOT EXISTS referral_rule (
    id              BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    enabled         TINYINT        NOT NULL DEFAULT 1 COMMENT '推荐计划是否启用',
    inviter_reward  DECIMAL(18, 6) NOT NULL DEFAULT 0 COMMENT '邀请人奖励积分',
    invitee_reward  DECIMAL(18, 6) NOT NULL DEFAULT 0 COMMENT '被邀请人奖励积分，一期只展示',
    reward_condition VARCHAR(16)   NOT NULL DEFAULT 'FIRST_PAY' COMMENT 'REGISTER / FIRST_PAY，一期只展示',
    valid_days      INT            NOT NULL DEFAULT 30 COMMENT '邀请链接有效天数',
    max_invites     INT            NOT NULL DEFAULT 50 COMMENT '单人最大邀请数',
    link_domain     VARCHAR(255)   NOT NULL DEFAULT '' COMMENT '邀请链接域名',
    poster_enabled  TINYINT        NOT NULL DEFAULT 1 COMMENT '是否启用邀请海报',
    remark          VARCHAR(255)   NOT NULL DEFAULT '' COMMENT '规则备注',
    created_at      DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at      DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted         TINYINT        NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_referral_rule_enabled (enabled, deleted)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '推荐奖励规则';

INSERT IGNORE INTO referral_relation (id, inviter_user_id, invitee_user_id, channel, status,
                                      reward, biz_no, registered_at, granted_at, note, deleted)
VALUES (1001, 1, 2, '邀请链接', 'PENDING', 20.000000, NULL,
        DATE_SUB(NOW(), INTERVAL 1 DAY), NULL, '待被邀请人完成首次充值', 0),
       (1002, 2, 1, '邀请链接', 'GRANTED', 20.000000, 'REFERRAL-1002',
        DATE_SUB(NOW(), INTERVAL 5 DAY), DATE_SUB(NOW(), INTERVAL 5 DAY), '注册后发放', 0),
       (1003, 1, 2, '邀请码', 'GRANTED', 30.000000, 'REFERRAL-1003',
        DATE_SUB(NOW(), INTERVAL 13 DAY), DATE_SUB(NOW(), INTERVAL 12 DAY), '首次付费后发放', 0),
       (1004, 2, 1, '邀请码', 'GRANTED', 20.000000, 'REFERRAL-1004',
        DATE_SUB(NOW(), INTERVAL 23 DAY), DATE_SUB(NOW(), INTERVAL 22 DAY), '注册后发放', 0),
       (1005, 1, 2, '邀请链接', 'PENDING', 20.000000, NULL,
        DATE_SUB(NOW(), INTERVAL 2 DAY), NULL, '等待手动补发', 0),
       (1006, 2, 1, '邀请码', 'VOID', 20.000000, NULL,
        DATE_SUB(NOW(), INTERVAL 16 DAY), NULL, '重复邀请已作废', 0),
       (1007, 1, 2, '邀请链接', 'GRANTED', 20.000000, 'REFERRAL-1007',
        DATE_SUB(NOW(), INTERVAL 30 DAY), DATE_SUB(NOW(), INTERVAL 29 DAY), '注册后发放', 0),
       (1008, 2, 1, '邀请链接', 'PENDING', 20.000000, NULL,
        DATE_SUB(NOW(), INTERVAL 3 DAY), NULL, '待满足条件', 0);

INSERT IGNORE INTO referral_rule (id, enabled, inviter_reward, invitee_reward, reward_condition,
                                  valid_days, max_invites, link_domain, poster_enabled, remark, deleted)
VALUES (1, 1, 20.000000, 10.000000, 'FIRST_PAY', 30, 50,
        'https://lingxi.ai/invite', 1, '奖励在满足条件后自动发放，也可在推荐记录中手动补发或作废。', 0);

-- ---------------------------------------------------------------------------
-- 9. 邀请关系补提现字段与提现记录表
-- ---------------------------------------------------------------------------
SET @lingxi_ddl = (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE referral_relation ADD COLUMN paid_amount DECIMAL(18, 6) NOT NULL DEFAULT 0 COMMENT ''被邀请人首充金额''',
        'SELECT 1')
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'referral_relation'
      AND column_name = 'paid_amount'
);
PREPARE lingxi_upgrade_stmt FROM @lingxi_ddl;
EXECUTE lingxi_upgrade_stmt;
DEALLOCATE PREPARE lingxi_upgrade_stmt;

SET @lingxi_ddl = (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE referral_relation ADD COLUMN paid_out TINYINT NOT NULL DEFAULT 0 COMMENT ''邀请人奖励是否已提现：0 否 / 1 是''',
        'SELECT 1')
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'referral_relation'
      AND column_name = 'paid_out'
);
PREPARE lingxi_upgrade_stmt FROM @lingxi_ddl;
EXECUTE lingxi_upgrade_stmt;
DEALLOCATE PREPARE lingxi_upgrade_stmt;

CREATE TABLE IF NOT EXISTS referral_withdrawal (
    id           BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id      BIGINT         NOT NULL COMMENT '提现用户 ID',
    amount       DECIMAL(18, 6) NOT NULL DEFAULT 0 COMMENT '提现积分',
    biz_no       VARCHAR(64)    NOT NULL COMMENT '钱包流水幂等键：REFERRAL-WITHDRAW-<用户ID>-<批次>',
    relation_ids VARCHAR(1000)  NOT NULL DEFAULT '' COMMENT '本次提现覆盖的邀请关系 ID，逗号分隔',
    created_at   DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    deleted      TINYINT        NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_referral_withdrawal_biz_no (biz_no),
    KEY idx_referral_withdrawal_user (user_id, deleted, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '推荐奖励提现记录';

-- 历史已发放奖励视为已提现，避免重复入账
UPDATE referral_relation SET paid_out = 1 WHERE status = 'GRANTED' AND biz_no IS NOT NULL AND paid_out = 0;
