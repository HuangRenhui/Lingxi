-- 灵犀初始化表结构（MySQL 8.0）
-- 说明：初始化阶段包含已落地模块（B1 用户、B7 任务、AI 应用、API Key、通知、设备、技能、连接器、B8 产物、B3 订单、B4 钱包、B5 订阅、B9 用量记录、B10 运营配置与用户优惠券）所需表。
-- 其余 B2/B6/B11-B12 表随模块迭代补充，规划见 docs/数据库设计.md。

SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS sys_user (
    id         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    username   VARCHAR(64)  NOT NULL COMMENT '用户名',
    password   VARCHAR(100) NOT NULL COMMENT 'BCrypt 密码',
    nickname   VARCHAR(64)           DEFAULT NULL COMMENT '昵称',
    role       VARCHAR(16)  NOT NULL DEFAULT 'USER' COMMENT '角色：ADMIN / USER',
    status     TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1 启用 / 0 禁用',
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted    TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0 未删除 / 1 已删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_sys_user_username (username)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '系统用户';

CREATE TABLE IF NOT EXISTS ai_task (
    id               BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id          BIGINT       NOT NULL COMMENT '属主用户',
    name             VARCHAR(128) NOT NULL COMMENT '任务名称',
    prompt_template  TEXT         NOT NULL COMMENT '提示词模板',
    model            VARCHAR(64)  NOT NULL COMMENT '执行模型',
    run_location     VARCHAR(16)  NOT NULL DEFAULT 'CLOUD' COMMENT 'CLOUD / LOCAL',
    device_id        BIGINT                DEFAULT NULL COMMENT '本机执行绑定的设备 ID',
    timezone         VARCHAR(64)  NOT NULL DEFAULT 'Asia/Shanghai' COMMENT 'IANA 时区',
    schedule_type    VARCHAR(16)  NOT NULL DEFAULT 'DAILY' COMMENT 'INTERVAL/HOURLY/DAILY/WEEKLY/CRON',
    cron_expr        VARCHAR(64)           DEFAULT NULL COMMENT 'cron 表达式',
    interval_minutes INT                   DEFAULT NULL COMMENT 'INTERVAL 间隔分钟数',
    execute_time     VARCHAR(5)            DEFAULT NULL COMMENT '执行时间 HH:mm',
    week_days        VARCHAR(16)           DEFAULT NULL COMMENT 'WEEKLY 星期集合 1-7',
    jitter_seconds   INT          NOT NULL DEFAULT 0 COMMENT '触发抖动 0-60 秒',
    max_rounds       INT          NOT NULL DEFAULT 50 COMMENT '单次运行最大轮次 1-50',
    status           VARCHAR(16)  NOT NULL DEFAULT 'ENABLED' COMMENT 'ENABLED / DISABLED',
    last_run_at      DATETIME              DEFAULT NULL COMMENT '最近一次运行时间',
    next_run_at      DATETIME              DEFAULT NULL COMMENT '下次计划运行时间',
    run_count        BIGINT       NOT NULL DEFAULT 0 COMMENT '累计运行次数',
    last_output      TEXT                  NULL COMMENT '上次运行结果摘要',
    created_at       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted          TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_ai_task_user (user_id),
    KEY idx_ai_task_schedule (status, next_run_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '定时任务定义';

CREATE TABLE IF NOT EXISTS ai_task_run (
    id             BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    task_id        BIGINT        NOT NULL COMMENT '任务 ID',
    user_id        BIGINT        NOT NULL COMMENT '属主用户',
    status         VARCHAR(16)   NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/RUNNING/SUCCESS/FAILED/ROUND_LIMIT/CANCELLED',
    channel        VARCHAR(16)   NOT NULL DEFAULT 'CLOUD_WORKER' COMMENT 'CLOUD_WORKER / LOCAL_RUNNER',
    trigger_type   VARCHAR(16)   NOT NULL DEFAULT 'SCHEDULE' COMMENT '触发方式：SCHEDULE / MANUAL',
    rounds         INT           NOT NULL DEFAULT 0 COMMENT '实际消耗轮次',
    prompt_final   TEXT                   NULL COMMENT '渲染后的提示词',
    result_summary TEXT                   NULL COMMENT '结果摘要',
    error          VARCHAR(1024)          NULL COMMENT '失败原因',
    started_at     DATETIME               NULL COMMENT '开始时间',
    finished_at    DATETIME               NULL COMMENT '结束时间',
    created_at     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_ai_task_run_task (task_id, started_at),
    KEY idx_ai_task_run_user (user_id, status)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '任务运行实例';

CREATE TABLE IF NOT EXISTS ai_task_run_step (
    id          BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    run_id      BIGINT        NOT NULL COMMENT '运行实例 ID',
    round_no    INT           NOT NULL DEFAULT 0 COMMENT '轮次，0 为准备阶段',
    role        VARCHAR(16)   NOT NULL COMMENT 'system/user/assistant/tool/error',
    content     TEXT                   NULL COMMENT '步骤内容',
    tool_type   VARCHAR(16)            DEFAULT NULL COMMENT 'SKILL / MCP',
    tool_id     BIGINT                 DEFAULT NULL COMMENT '工具 ID',
    tool_name   VARCHAR(128)           DEFAULT NULL COMMENT '工具名称快照',
    created_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_run_step (run_id, round_no, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '任务运行步骤';

CREATE TABLE IF NOT EXISTS ai_task_skill_auth (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    task_id     BIGINT       NOT NULL COMMENT '任务 ID',
    user_id     BIGINT       NOT NULL COMMENT '属主用户',
    skill_id    BIGINT       NOT NULL COMMENT '技能 ID',
    skill_name  VARCHAR(128) NOT NULL DEFAULT '' COMMENT '授权时技能名称快照',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    deleted     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_task_skill (task_id, deleted),
    KEY idx_task_skill_user (user_id, deleted)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '任务技能授权';

CREATE TABLE IF NOT EXISTS ai_task_mcp_auth (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    task_id     BIGINT       NOT NULL COMMENT '任务 ID',
    user_id     BIGINT       NOT NULL COMMENT '属主用户',
    mcp_id      BIGINT       NOT NULL COMMENT '连接器 ID',
    mcp_name    VARCHAR(128) NOT NULL DEFAULT '' COMMENT '授权时连接器名称快照',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    deleted     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_task_mcp (task_id, deleted),
    KEY idx_task_mcp_user (user_id, deleted)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '任务 MCP 授权';

CREATE TABLE IF NOT EXISTS ai_application (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id     BIGINT       NOT NULL COMMENT '属主用户',
    name        VARCHAR(64)  NOT NULL COMMENT '应用名称',
    description VARCHAR(255)          DEFAULT NULL COMMENT '应用描述',
    app_type    VARCHAR(16)  NOT NULL DEFAULT 'GENERAL' COMMENT 'GENERAL / IMAGE / VIDEO / AUDIO',
    status      TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1 启用 / 0 禁用',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_ai_application_user (user_id, deleted)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = 'AI 应用';

CREATE TABLE IF NOT EXISTS api_key (
    id         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id    BIGINT       NOT NULL COMMENT '属主用户',
    name       VARCHAR(64)  NOT NULL COMMENT '密钥名称',
    key_prefix VARCHAR(16)  NOT NULL COMMENT '展示前缀',
    key_hash   CHAR(64)     NOT NULL COMMENT 'SHA-256 摘要',
    status     TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1 启用 / 0 禁用',
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted    TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_api_key_hash (key_hash),
    KEY idx_api_key_user (user_id, deleted)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = 'API Key';

CREATE TABLE IF NOT EXISTS notification (
    id         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id    BIGINT       NOT NULL COMMENT '接收用户',
    title      VARCHAR(128) NOT NULL COMMENT '标题',
    content    VARCHAR(500)          DEFAULT NULL COMMENT '正文',
    type       VARCHAR(16)  NOT NULL DEFAULT 'SYSTEM' COMMENT 'SYSTEM / TASK / BILLING',
    read_flag  TINYINT      NOT NULL DEFAULT 0 COMMENT '已读：1 是 / 0 否',
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted    TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_notification_user (user_id, read_flag, deleted)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '站内通知';

CREATE TABLE IF NOT EXISTS user_device (
    id             BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id        BIGINT      NOT NULL COMMENT '属主用户',
    name           VARCHAR(64) NOT NULL COMMENT '设备名称',
    os             VARCHAR(32)          DEFAULT NULL COMMENT '操作系统',
    browser        VARCHAR(32)          DEFAULT NULL COMMENT '浏览器',
    ip             VARCHAR(45)          DEFAULT NULL COMMENT '登录 IP',
    location       VARCHAR(64)          DEFAULT NULL COMMENT '登录地',
    current_flag   TINYINT     NOT NULL DEFAULT 0 COMMENT '当前设备：1 是 / 0 否',
    session_id     VARCHAR(64)          DEFAULT NULL COMMENT '登录会话标识（JWT jti），用于设备下线真正失效令牌',
    last_active_at DATETIME             DEFAULT NULL COMMENT '最近活跃时间',
    created_at     DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at     DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted        TINYINT     NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_user_device_user (user_id, deleted)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '登录设备';

CREATE TABLE IF NOT EXISTS ai_skill (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id     BIGINT       NOT NULL COMMENT '属主用户',
    name        VARCHAR(64)  NOT NULL COMMENT '技能名称，以 / 开头',
    description VARCHAR(255)          DEFAULT NULL COMMENT '技能简介',
    content     TEXT         NOT NULL COMMENT '技能内容（Markdown）',
    category    VARCHAR(16)  NOT NULL DEFAULT 'COMMUNITY' COMMENT 'OFFICIAL / COMMUNITY',
    status      TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1 启用 / 0 停用',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_ai_skill_user (user_id, deleted)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '技能定义';

CREATE TABLE IF NOT EXISTS ai_mcp_server (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id     BIGINT       NOT NULL COMMENT '属主用户',
    name        VARCHAR(64)  NOT NULL COMMENT '连接器名称',
    description VARCHAR(255)          DEFAULT NULL COMMENT '连接器简介',
    server_type VARCHAR(16)  NOT NULL DEFAULT 'HTTP' COMMENT 'HTTP / SSE / STDIO',
    endpoint    VARCHAR(512)          DEFAULT NULL COMMENT '服务地址或启动命令',
    status      TINYINT      NOT NULL DEFAULT 0 COMMENT '状态：1 已连接 / 0 未连接',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_ai_mcp_server_user (user_id, deleted)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '连接器（MCP Server）';

CREATE TABLE IF NOT EXISTS artifact (
    id         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id    BIGINT       NOT NULL COMMENT '属主用户',
    title      VARCHAR(128) NOT NULL COMMENT '作品标题',
    type       VARCHAR(16)  NOT NULL COMMENT 'IMAGE / VIDEO / AUDIO',
    tool_key   VARCHAR(64)           DEFAULT NULL COMMENT '创作工具标识',
    tool_name  VARCHAR(64)           DEFAULT NULL COMMENT '创作工具名称',
    prompt     TEXT                  NULL COMMENT '生成提示词',
    url        VARCHAR(512) NOT NULL COMMENT '产物地址或对象存储 Key',
    poster_url VARCHAR(512)          DEFAULT NULL COMMENT '视频封面地址',
    size_bytes BIGINT       NOT NULL DEFAULT 0 COMMENT '文件大小（字节）',
    favorite   TINYINT      NOT NULL DEFAULT 0 COMMENT '收藏：1 是 / 0 否',
    trashed    TINYINT      NOT NULL DEFAULT 0 COMMENT '回收站：1 是 / 0 否',
    status     VARCHAR(16)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / APPROVED / REJECTED',
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted    TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_artifact_user (user_id, deleted, trashed),
    KEY idx_artifact_user_created (user_id, created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '创作产物';

CREATE TABLE IF NOT EXISTS biz_order (
    id          BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    order_no    VARCHAR(32)    NOT NULL COMMENT '订单号',
    user_id     BIGINT         NOT NULL COMMENT '下单用户',
    description VARCHAR(128)   NOT NULL COMMENT '订单描述',
    type        VARCHAR(16)    NOT NULL DEFAULT 'CONSUME' COMMENT 'RECHARGE/SUBSCRIPTION/CONSUME/REDEEM',
    amount      DECIMAL(18, 6) NOT NULL DEFAULT 0 COMMENT '订单金额（积分）',
    pay_method  VARCHAR(16)             DEFAULT NULL COMMENT 'ALIPAY/WECHAT/REDEEM/CREDITS',
    status      VARCHAR(16)    NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/PAID/CANCELLED/REFUNDING/REFUNDED',
    paid_at     DATETIME                DEFAULT NULL COMMENT '支付完成时间',
    created_at  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted     TINYINT        NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_biz_order_no (order_no),
    KEY idx_biz_order_user (user_id, deleted, id),
    -- 资金类表必须能追溯到真实用户，避免脏数据产生孤儿订单
    CONSTRAINT fk_biz_order_user FOREIGN KEY (user_id) REFERENCES sys_user (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '业务订单';

CREATE TABLE IF NOT EXISTS refund_request (
    id          BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    refund_no   VARCHAR(32)    NOT NULL COMMENT '退款单号，对外展示且唯一',
    order_no    VARCHAR(32)    NOT NULL COMMENT '关联订单号',
    user_id     BIGINT         NOT NULL COMMENT '申请用户',
    amount      DECIMAL(18, 6) NOT NULL DEFAULT 0 COMMENT '退款金额（积分），与订单金额一致',
    type        VARCHAR(16)    NOT NULL DEFAULT 'CONSUME' COMMENT '订单类型快照：RECHARGE/SUBSCRIPTION/CONSUME/REDEEM',
    reason      VARCHAR(255)   NOT NULL COMMENT '退款原因',
    status      VARCHAR(16)    NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/REJECTED',
    applied_at  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '申请时间',
    handled_at  DATETIME                DEFAULT NULL COMMENT '审核时间',
    handle_note VARCHAR(255)            DEFAULT NULL COMMENT '审核备注：退款说明或拒绝原因',
    created_at  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted     TINYINT        NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_refund_request_no (refund_no),
    KEY idx_refund_request_status (status, deleted, id),
    KEY idx_refund_request_user (user_id, deleted, id),
    CONSTRAINT fk_refund_request_user FOREIGN KEY (user_id) REFERENCES sys_user (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '退款申请单';

CREATE TABLE IF NOT EXISTS wallet_account (
    id             BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id        BIGINT         NOT NULL COMMENT '属主用户',
    balance        DECIMAL(18, 6) NOT NULL DEFAULT 0 COMMENT '可用余额（积分）',
    frozen         DECIMAL(18, 6) NOT NULL DEFAULT 0 COMMENT '冻结金额（积分）',
    total_recharge DECIMAL(18, 6) NOT NULL DEFAULT 0 COMMENT '累计充值（积分）',
    total_spent    DECIMAL(18, 6) NOT NULL DEFAULT 0 COMMENT '累计消费（积分）',
    created_at     DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at     DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted        TINYINT        NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_wallet_account_user (user_id, deleted),
    CONSTRAINT fk_wallet_account_user FOREIGN KEY (user_id) REFERENCES sys_user (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '钱包账户';

CREATE TABLE IF NOT EXISTS wallet_transaction (
    id         BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id    BIGINT         NOT NULL COMMENT '属主用户',
    type       VARCHAR(16)    NOT NULL COMMENT 'RECHARGE/CONSUME/REWARD/REFUND/FREEZE/UNFREEZE',
    amount     DECIMAL(18, 6) NOT NULL COMMENT '变动值，正增负减',
    balance    DECIMAL(18, 6) NOT NULL COMMENT '变动后余额',
    note       VARCHAR(255)            DEFAULT NULL COMMENT '备注',
    biz_no     VARCHAR(64)             DEFAULT NULL COMMENT '业务幂等键，如 ORDER-<订单号>',
    created_at DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    -- 幂等键唯一：支付回调/客户端重试只会入账一次（NULL 不受唯一约束限制）
    UNIQUE KEY uk_wallet_transaction_biz_no (biz_no),
    KEY idx_wallet_transaction_user (user_id, id),
    CONSTRAINT fk_wallet_transaction_user FOREIGN KEY (user_id) REFERENCES sys_user (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '钱包流水（只追加）';

CREATE TABLE IF NOT EXISTS subscription_plan (
    id                BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    plan_key          VARCHAR(32)    NOT NULL COMMENT '套餐标识',
    name              VARCHAR(64)    NOT NULL COMMENT '套餐名称',
    monthly_price     DECIMAL(18, 6) NOT NULL DEFAULT 0 COMMENT '月付价格（积分）',
    yearly_price      DECIMAL(18, 6) NOT NULL DEFAULT 0 COMMENT '年付价格（积分）',
    credits_per_month INT            NOT NULL DEFAULT 0 COMMENT '每周期积分',
    tag               VARCHAR(32)             DEFAULT NULL COMMENT '角标文案',
    features          TEXT                    NULL COMMENT '权益说明，按换行分隔',
    enabled           TINYINT        NOT NULL DEFAULT 1 COMMENT '上架：1 是 / 0 否',
    sort_order        INT            NOT NULL DEFAULT 0 COMMENT '排序值',
    created_at        DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at        DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted           TINYINT        NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_subscription_plan_key (plan_key)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '订阅套餐';

CREATE TABLE IF NOT EXISTS user_subscription (
    id                BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id           BIGINT      NOT NULL COMMENT '订阅用户',
    plan_key          VARCHAR(32) NOT NULL COMMENT '套餐标识快照',
    plan_name         VARCHAR(64) NOT NULL COMMENT '套餐名称快照',
    cycle             VARCHAR(16) NOT NULL DEFAULT 'MONTHLY' COMMENT 'MONTHLY / YEARLY',
    status            VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE / EXPIRED / CANCELLED',
    -- 生效标记：ACTIVE 时为 1，失效置 NULL；MySQL 唯一索引允许多个 NULL，
    -- 因此 (user_id, active_flag) 唯一键能在数据库层保证「每用户最多一条生效订阅」
    active_flag       TINYINT              DEFAULT NULL COMMENT '生效标记：1 生效 / NULL 失效',
    auto_renew        TINYINT     NOT NULL DEFAULT 1 COMMENT '自动续费：1 是 / 0 否',
    started_at        DATETIME    NOT NULL COMMENT '本周期开始时间',
    expires_at        DATETIME    NOT NULL COMMENT '本周期结束时间',
    credits_per_month INT         NOT NULL DEFAULT 0 COMMENT '周期内可用积分快照',
    credits_used      INT         NOT NULL DEFAULT 0 COMMENT '周期内已用积分',
    created_at        DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at        DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted           TINYINT     NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_subscription_active (user_id, active_flag, deleted),
    KEY idx_user_subscription_user (user_id, status, deleted),
    CONSTRAINT fk_user_subscription_user FOREIGN KEY (user_id) REFERENCES sys_user (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '用户订阅与历史';

CREATE TABLE IF NOT EXISTS marketing_coupon (
    id         BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    name       VARCHAR(64)   NOT NULL COMMENT '优惠券名称',
    type       VARCHAR(16)   NOT NULL DEFAULT 'FULL_REDUCTION' COMMENT 'FULL_REDUCTION 满减 / DISCOUNT 折扣',
    value      DECIMAL(12, 2) NOT NULL DEFAULT 0 COMMENT '面额：满减为金额，折扣为 0-1 折扣率',
    threshold  DECIMAL(12, 2) NOT NULL DEFAULT 0 COMMENT '使用门槛，0 为无门槛',
    total      INT           NOT NULL DEFAULT 0 COMMENT '发放总量',
    claimed    INT           NOT NULL DEFAULT 0 COMMENT '已领取数量',
    valid_from DATE                   DEFAULT NULL COMMENT '有效期开始',
    valid_to   DATE                   DEFAULT NULL COMMENT '有效期结束',
    enabled    TINYINT       NOT NULL DEFAULT 1 COMMENT '启用：1 是 / 0 否',
    created_at DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted    TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_marketing_coupon_enabled (enabled, deleted)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '营销优惠券';

CREATE TABLE IF NOT EXISTS redeem_code (
    id         BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    code       VARCHAR(32)   NOT NULL COMMENT '兑换码',
    amount     DECIMAL(12, 2) NOT NULL COMMENT '面额（积分）',
    status     VARCHAR(16)   NOT NULL DEFAULT 'UNUSED' COMMENT 'UNUSED / USED / VOID',
    expires_at DATE                   DEFAULT NULL COMMENT '有效期至',
    used_by    BIGINT                 DEFAULT NULL COMMENT '使用人',
    used_at    DATETIME               DEFAULT NULL COMMENT '使用时间',
    created_at DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    deleted    TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_redeem_code_code (code),
    KEY idx_redeem_code_status (status, deleted)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '积分兑换码';

CREATE TABLE IF NOT EXISTS billing_rule (
    id              BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    category        VARCHAR(16)    NOT NULL COMMENT '计费类型：对话 / 图片 / 视频 / 音乐',
    target          VARCHAR(64)    NOT NULL COMMENT '应用名称（与目录 appKey 对齐）',
    model           VARCHAR(64)    NOT NULL COMMENT '模型展示名',
    model_key       VARCHAR(64)    NOT NULL DEFAULT '' COMMENT '模型标识（与 model_catalog.model_key 对齐，网关按此匹配）',
    unit            VARCHAR(32)    NOT NULL COMMENT '计费单位',
    price_in        DECIMAL(18, 6) NOT NULL DEFAULT 0 COMMENT '输入单价（积分）',
    price_out       DECIMAL(18, 6) NOT NULL DEFAULT 0 COMMENT '输出单价（积分）',
    price_cached_in DECIMAL(18, 6) NOT NULL DEFAULT 0 COMMENT '缓存输入单价（积分）',
    cost_in         DECIMAL(18, 6) NOT NULL DEFAULT 0 COMMENT '输入成本（积分）',
    cost_out        DECIMAL(18, 6) NOT NULL DEFAULT 0 COMMENT '输出成本（积分）',
    multiplier      DECIMAL(8, 2)  NOT NULL DEFAULT 1 COMMENT '计价倍率',
    enabled         TINYINT        NOT NULL DEFAULT 1 COMMENT '启用：1 是 / 0 否',
    created_at      DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at      DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted         TINYINT        NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_billing_rule_target (target, model_key, deleted)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '计费规则';

CREATE TABLE IF NOT EXISTS model_channel (
    id                BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    name              VARCHAR(64)  NOT NULL COMMENT '渠道名称',
    provider          VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '上游服务商',
    base_url          VARCHAR(255) NOT NULL COMMENT 'OpenAI 兼容接口根地址',
    model             VARCHAR(128) NOT NULL COMMENT '上游模型标识',
    api_key_encrypted VARCHAR(512) NOT NULL COMMENT 'AES-GCM 加密后的上游 Key',
    api_key_preview   VARCHAR(64)  NOT NULL DEFAULT '' COMMENT 'Key 掩码，仅用于展示',
    weight            INT          NOT NULL DEFAULT 100 COMMENT '路由权重',
    rpm               INT          NOT NULL DEFAULT 300 COMMENT '每分钟请求数配置，一期仅保存与展示',
    concurrency       INT          NOT NULL DEFAULT 20 COMMENT '最大并发配置，一期仅保存与展示',
    retries           INT          NOT NULL DEFAULT 2 COMMENT '失败重试配置，一期仅保存与展示',
    health_status     VARCHAR(16)  NOT NULL DEFAULT 'HEALTHY' COMMENT '健康状态：HEALTHY / UNHEALTHY',
    enabled           TINYINT      NOT NULL DEFAULT 1 COMMENT '启用：1 是 / 0 否',
    timeout_seconds   INT          NOT NULL DEFAULT 60 COMMENT '上游调用超时（秒）',
    created_at        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted           TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_model_channel_model (model, enabled, deleted),
    KEY idx_model_channel_health (health_status, enabled)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '模型上游渠道';

CREATE TABLE IF NOT EXISTS user_coupon (
    id         BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id    BIGINT      NOT NULL COMMENT '领取用户',
    coupon_id  BIGINT      NOT NULL COMMENT '优惠券模板 ID',
    status     VARCHAR(16) NOT NULL DEFAULT 'UNUSED' COMMENT 'UNUSED / USED / EXPIRED',
    claimed_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '领取时间',
    used_at    DATETIME             DEFAULT NULL COMMENT '核销时间',
    order_no   VARCHAR(32)          DEFAULT NULL COMMENT '核销订单号',
    created_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    -- 同一用户同一张券只能领取一次，防重复领取与并发超发
    UNIQUE KEY uk_user_coupon_user_coupon (user_id, coupon_id),
    KEY idx_user_coupon_user_status (user_id, status),
    KEY idx_user_coupon_coupon (coupon_id, status),
    CONSTRAINT fk_user_coupon_user FOREIGN KEY (user_id) REFERENCES sys_user (id),
    CONSTRAINT fk_user_coupon_coupon FOREIGN KEY (coupon_id) REFERENCES marketing_coupon (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '用户优惠券领取与核销';

CREATE TABLE IF NOT EXISTS moderation_sensitive_word (
    id         BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    word       VARCHAR(64) NOT NULL COMMENT '敏感词',
    category   VARCHAR(32) NOT NULL DEFAULT '其他' COMMENT '分类',
    level      VARCHAR(8)  NOT NULL DEFAULT '中' COMMENT '级别：高 / 中 / 低',
    hits       INT         NOT NULL DEFAULT 0 COMMENT '命中次数',
    enabled    TINYINT     NOT NULL DEFAULT 1 COMMENT '是否启用',
    created_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted    TINYINT     NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_sensitive_word_word (word, deleted),
    KEY idx_sensitive_word_category (category, deleted)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '内容审核敏感词';

CREATE TABLE IF NOT EXISTS usage_record (
    id             BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    user_id        BIGINT         NOT NULL COMMENT '调用用户',
    request_id     VARCHAR(64)    NOT NULL COMMENT '请求幂等键',
    service        VARCHAR(16)    NOT NULL COMMENT 'CHAT / IMAGE / VIDEO / MUSIC',
    operation      VARCHAR(64)    NOT NULL COMMENT '接口操作，如 chat/completions',
    model          VARCHAR(128)   NOT NULL COMMENT '模型标识',
    status_code    INT            NOT NULL DEFAULT 200 COMMENT '上游返回状态码',
    duration_ms    INT            NOT NULL DEFAULT 0 COMMENT '耗时（毫秒）',
    input_tokens   INT            NOT NULL DEFAULT 0 COMMENT '输入 tokens',
    output_tokens  INT            NOT NULL DEFAULT 0 COMMENT '输出 tokens（含推理 tokens）',
    cached_tokens  INT            NOT NULL DEFAULT 0 COMMENT '缓存输入 tokens',
    unit_count     DECIMAL(18, 6) NOT NULL DEFAULT 0 COMMENT '非对话类计费量（张/秒/首）',
    cost_amount    DECIMAL(18, 6) NOT NULL DEFAULT 0 COMMENT '上游成本（积分口径）',
    charge_credits DECIMAL(18, 6) NOT NULL DEFAULT 0 COMMENT '用户实际扣减积分',
    balance_after  DECIMAL(18, 6) NOT NULL DEFAULT 0 COMMENT '扣费后余额',
    channel_id     BIGINT                  DEFAULT NULL COMMENT '实际命中的渠道 ID',
    error_message  VARCHAR(255)            DEFAULT NULL COMMENT '失败原因摘要',
    created_at     DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '调用时间',
    deleted        TINYINT        NOT NULL DEFAULT 0 COMMENT '逻辑删除：0 正常 / 1 已删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_usage_record_request (request_id),
    KEY idx_usage_record_user_time (user_id, created_at),
    KEY idx_usage_record_channel_time (channel_id, created_at),
    KEY idx_usage_record_time (created_at),
    KEY idx_usage_record_model (model),
    KEY idx_usage_record_service (service),
    CONSTRAINT fk_usage_record_user FOREIGN KEY (user_id) REFERENCES sys_user (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '模型调用用量记录';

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

CREATE TABLE IF NOT EXISTS model_catalog (
    id            BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    model_key     VARCHAR(64)    NOT NULL COMMENT '模型标识（slug）',
    name          VARCHAR(64)    NOT NULL COMMENT '展示名称',
    app_key       VARCHAR(48)    NOT NULL COMMENT '应用/图标 key',
    vendor        VARCHAR(48)    NOT NULL DEFAULT '' COMMENT '厂商',
    provider      VARCHAR(64)    NOT NULL DEFAULT '' COMMENT '上游平台名',
    category      VARCHAR(16)    NOT NULL DEFAULT 'chat' COMMENT 'chat/image/video/music',
    capabilities  VARCHAR(255)   NOT NULL DEFAULT '' COMMENT '能力标签，逗号分隔',
    unit          VARCHAR(24)    NOT NULL DEFAULT '' COMMENT '计费单位',
    price         DECIMAL(18, 6) NOT NULL DEFAULT 0 COMMENT '单价',
    multiplier    DECIMAL(8, 2)  NOT NULL DEFAULT 1 COMMENT '倍率',
    context       VARCHAR(24)    NOT NULL DEFAULT '—' COMMENT '上下文长度',
    default_temp  DECIMAL(3, 1)  NOT NULL DEFAULT 0.7 COMMENT '默认温度',
    max_output    INT            NOT NULL DEFAULT 8192 COMMENT '最大输出',
    sort          INT            NOT NULL DEFAULT 0 COMMENT '排序',
    description   VARCHAR(255)   NOT NULL DEFAULT '' COMMENT '说明',
    recommended   TINYINT        NOT NULL DEFAULT 0 COMMENT '推荐位',
    enabled       TINYINT        NOT NULL DEFAULT 1 COMMENT '是否上架',
    created_at    DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at    DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted       TINYINT        NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_model_catalog_key (model_key, deleted),
    KEY idx_model_catalog_app (app_key, enabled, deleted, sort)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '模型目录（卖什么模型）';

CREATE TABLE IF NOT EXISTS operation_log (
    id          BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    operator_id BIGINT        NOT NULL DEFAULT 0 COMMENT '操作人用户 ID',
    operator    VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '操作人用户名',
    module      VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '后台模块',
    action      VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '操作动作',
    target      VARCHAR(255)  NOT NULL DEFAULT '' COMMENT '操作对象或请求路径',
    ip          VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '来源 IP',
    result      VARCHAR(16)   NOT NULL DEFAULT 'SUCCESS' COMMENT 'SUCCESS / FAILED',
    detail      VARCHAR(1000) NOT NULL DEFAULT '' COMMENT '请求说明或异常摘要',
    duration_ms INT           NOT NULL DEFAULT 0 COMMENT '耗时（毫秒）',
    created_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
    deleted     TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_operation_log_created (created_at, deleted),
    KEY idx_operation_log_filter (module, result, deleted, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '管理端操作日志';

CREATE TABLE IF NOT EXISTS application_switch (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    app_key     VARCHAR(64)  NOT NULL COMMENT '应用/工具标识（来自前端 config/tools）',
    enabled     TINYINT      NOT NULL DEFAULT 1 COMMENT '是否启用：1 是 / 0 否',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_application_switch_key (app_key)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '管理端应用与工具开关';

CREATE TABLE IF NOT EXISTS subscription_plan_log (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    plan_id     BIGINT       NOT NULL DEFAULT 0 COMMENT '套餐 ID',
    plan_name   VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '套餐名称快照',
    action      VARCHAR(500) NOT NULL DEFAULT '' COMMENT '变更内容（before → after）',
    operator    VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '操作人用户名',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '变更时间',
    PRIMARY KEY (id),
    KEY idx_plan_log_created (created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT = '订阅套餐变更记录';
