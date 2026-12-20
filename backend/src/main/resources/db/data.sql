-- 灵犀初始化数据（幂等，可重复执行）
-- 警告：本脚本包含演示管理员账号，仅用于本地开发环境。
-- 生产环境请勿执行本脚本，或执行后立即通过环境变量/管理接口重置管理员口令；口令不以明文写入仓库。

INSERT IGNORE INTO sys_user (id, username, password, nickname, role, status, deleted)
VALUES (1, 'admin', '$2b$10$TyGTQFtbQpWK9kseDlLHC.YyE/kMhpNgdvTJ7b5YsqRL.5Rnw09NC', '演示管理员', 'ADMIN', 1, 0),
       (2, 'demo', '$2b$10$TyGTQFtbQpWK9kseDlLHC.YyE/kMhpNgdvTJ7b5YsqRL.5Rnw09NC', '演示用户', 'USER', 0, 0);

INSERT IGNORE INTO ai_task (id, user_id, name, prompt_template, model, run_location, timezone,
                            schedule_type, execute_time, week_days, jitter_seconds, max_rounds,
                            status, run_count, deleted)
VALUES (1, 1, '每日 AI 资讯汇总',
        '总结 {{date}} 的 AI 行业资讯，这是第 {{run_count}} 次运行。上次结果摘要：{{last_output}}',
        'gpt-4o', 'CLOUD', 'Asia/Shanghai', 'DAILY', '09:00', NULL, 30, 50, 'ENABLED', 0, 0),
       (2, 1, '每周竞品观察',
        '整理本周竞品动态并输出要点，重点关注产品更新与定价变化。',
        'claude-3-5-sonnet', 'LOCAL', 'Asia/Shanghai', 'WEEKLY', '18:00', '5', 0, 30, 'DISABLED', 0, 0);

INSERT IGNORE INTO ai_application (id, user_id, name, description, app_type, status, deleted)
VALUES (1, 1, '商品海报工厂', '上传商品图，批量生成营销海报与详情页配图。', 'IMAGE', 1, 0),
       (2, 1, '短视频脚本助手', '根据主题生成分镜、口播文案与发布标题。', 'VIDEO', 1, 0);

INSERT IGNORE INTO notification (id, user_id, title, content, type, read_flag, deleted)
VALUES (1, 1, '每日资讯任务已完成', '「每日 AI 资讯汇总」第 12 次运行完成，可在任务中心查看结果。', 'TASK', 0, 0),
       (2, 1, '本月积分即将用完', '当前额度剩余 18%，可在钱包页面充值或升级套餐。', 'BILLING', 0, 0),
       (3, 1, '新设备登录提醒', '检测到 Chrome / macOS 设备登录，如非本人操作请及时修改密码。', 'SYSTEM', 1, 0);

INSERT IGNORE INTO user_device (id, user_id, name, os, browser, ip, location, current_flag, last_active_at, deleted)
VALUES (1, 1, '工作台 MacBook', 'macOS 15', 'Chrome 131', '127.0.0.1', '本地', 1, NOW(), 0),
       (2, 1, '备用 Windows', 'Windows 11', 'Edge 131', '192.168.1.20', '局域网', 0, NOW(), 0);

INSERT IGNORE INTO ai_skill (id, user_id, name, description, content, category, status, deleted)
VALUES (1, 1, '/github', '管理 GitHub issues、pull requests、仓库检索与 Actions 工作流。',
        '# GitHub\n\n当用户提到仓库、Issue、PR 或发布时使用本技能。', 'OFFICIAL', 1, 0),
       (2, 1, '/web-search', '联网检索并提取网页正文，返回带来源的摘要。',
        '# Web Search\n\n搜索公开网页，抓取正文并给出引用。', 'OFFICIAL', 1, 0),
       (3, 1, '/weekly-report', '整理一周数据并生成结构化周报。',
        '# Weekly Report\n\n汇总本周数据，输出要点、图表说明与结论。', 'COMMUNITY', 1, 0);

INSERT IGNORE INTO ai_mcp_server (id, user_id, name, description, server_type, endpoint, status, deleted)
VALUES (1, 1, 'GitHub', '管理仓库、Issue、Pull Request 与 Actions 工作流。',
        'HTTP', 'https://mcp.example.com/github', 1, 0),
       (2, 1, 'Notion', '读写 Notion 页面与数据库，同步项目进度。',
        'SSE', 'https://mcp.example.com/notion/sse', 0, 0);

INSERT IGNORE INTO artifact (id, user_id, title, type, tool_key, tool_name, prompt, url, poster_url,
                             size_bytes, favorite, trashed, status, deleted)
VALUES (1, 1, '蓝调雪后山地旅舍', 'IMAGE', 'nanobanana', 'Nano Banana',
        '覆雪木石旅舍坐落冷蓝山林，窗内暖光与入口灯笼，安静归宿感，电影感构图。',
        '/images/showcase-sc-nano-lodge.jpg', NULL, 2516582, 1, 0, 'APPROVED', 0),
       (2, 1, '墨河山径初醒', 'VIDEO', 'seedance', 'SeeDance',
        '黑色河流笔触向下流动，纸层山峦徐徐展开，朱红小径从雾中浮现，东方水墨动画。',
        '/media/demo-video-ink.mp4', '/images/showcase-sc-seedance-ink.jpg', 19503514, 0, 0, 'APPROVED', 0);

INSERT IGNORE INTO wallet_account (id, user_id, balance, frozen, total_recharge, total_spent, deleted)
VALUES (1, 1, 128.600000, 6.400000, 500.000000, 371.400000, 0);

INSERT IGNORE INTO wallet_transaction (id, user_id, type, amount, balance, note, created_at)
VALUES (1, 1, 'CONSUME', -2.100000, 128.600000, 'Kling · 视频生成', DATE_SUB(NOW(), INTERVAL 2 HOUR)),
       (2, 1, 'CONSUME', -0.370000, 130.700000, 'SeeDream · 图片生成', DATE_SUB(NOW(), INTERVAL 4 HOUR)),
       (3, 1, 'RECHARGE', 30.000000, 139.470000, '支付宝充值 · ¥30.00', DATE_SUB(NOW(), INTERVAL 2 DAY)),
       (4, 1, 'REWARD', 20.000000, 109.470000, '邀请好友注册奖励', DATE_SUB(NOW(), INTERVAL 2 DAY)),
       (5, 1, 'REFUND', 4.200000, 90.030000, 'Sora 任务失败自动退回', DATE_SUB(NOW(), INTERVAL 5 DAY));

INSERT IGNORE INTO subscription_plan (id, plan_key, name, monthly_price, yearly_price, credits_per_month,
                                      tag, features, enabled, sort_order, deleted)
VALUES (1, 'free', '体验版', 0, 0, 200, NULL,
        '每月 200 积分\n全部对话应用\n基础图片生成\n任务最多保留 7 天\n社区支持', 1, 1, 0),
       (2, 'pro', '专业版', 68, 680, 3000, '最受欢迎',
        '每月 3000 积分\n全部对话与创作工具\n视频生成 4K 输出\n并行任务 5 个\n定时任务保留 90 天\n优先客服支持', 1, 2, 0),
       (3, 'ultra', '旗舰版', 168, 1680, 12000, NULL,
        '每月 12000 积分\n全部模型与最高档位\n并行任务 20 个\n任务与产物永久保留\n自定义 Skills 与连接器\n专属技术支持', 1, 3, 0);

INSERT IGNORE INTO user_subscription (id, user_id, plan_key, plan_name, cycle, status, active_flag, auto_renew,
                                      started_at, expires_at, credits_per_month, credits_used, deleted)
VALUES (1, 1, 'pro', '专业版', 'MONTHLY', 'ACTIVE', 1, 1,
        DATE_SUB(NOW(), INTERVAL 12 DAY), DATE_ADD(NOW(), INTERVAL 18 DAY), 3000, 1284, 0);

INSERT IGNORE INTO biz_order (id, order_no, user_id, description, type, amount, pay_method, status, paid_at, deleted)
VALUES (1, 'LX202611180006', 1, '专业版订阅 · 月付', 'SUBSCRIPTION', 68.000000, 'ALIPAY', 'PAID',
        DATE_SUB(NOW(), INTERVAL 1 DAY), 0),
       (2, 'LX202611170012', 1, '积分充值', 'RECHARGE', 200.000000, 'WECHAT', 'PAID',
        DATE_SUB(NOW(), INTERVAL 2 DAY), 0),
       (3, 'LX202611150003', 1, 'SeeDance · 视频生成', 'CONSUME', 8.400000, 'ALIPAY', 'PAID',
        DATE_SUB(NOW(), INTERVAL 4 DAY), 0),
       (4, 'LX202611130009', 1, '积分充值', 'RECHARGE', 50.000000, 'WECHAT', 'PENDING',
        NULL, 0);

INSERT IGNORE INTO refund_request (id, refund_no, order_no, user_id, amount, type, reason, status,
                                   applied_at, handled_at, handle_note, deleted)
VALUES (1, 'RF202611180001', 'LX202611180006', 1, 68.000000, 'SUBSCRIPTION', '重复购买，需要退回本月订阅费用', 'PENDING',
        DATE_SUB(NOW(), INTERVAL 20 HOUR), NULL, NULL, 0),
       (2, 'RF202611160002', 'LX202611150003', 1, 8.400000, 'CONSUME', '视频任务未出片，申请退回积分', 'PENDING',
        DATE_SUB(NOW(), INTERVAL 3 DAY), NULL, NULL, 0),
       (3, 'RF202611170003', 'LX202611170012', 1, 200.000000, 'RECHARGE', '充值金额选错，未产生消费', 'REJECTED',
        DATE_SUB(NOW(), INTERVAL 2 DAY), DATE_SUB(NOW(), INTERVAL 1 DAY), '已核实充值积分已使用，不予退款', 0);

INSERT IGNORE INTO usage_record (id, user_id, request_id, service, operation, model, status_code,
                                 duration_ms, input_tokens, output_tokens, cached_tokens, unit_count,
                                 cost_amount, charge_credits, balance_after, channel_id, error_message,
                                 created_at, deleted)
VALUES (1, 1, 'SEED-USAGE-0001', 'CHAT', 'chat/completions', 'gpt-4o', 200,
        1200, 320, 120, 48, 0, 0.120000, 0.200000, 128.600000, 1, NULL,
        DATE_SUB(NOW(), INTERVAL 1 HOUR), 0),
       (2, 1, 'SEED-USAGE-0002', 'IMAGE', 'images/generations', 'nano-banana', 200,
        3400, 0, 0, 0, 1, 0.100000, 0.140000, 128.400000, 1, NULL,
        DATE_SUB(NOW(), INTERVAL 3 HOUR), 0),
       (3, 1, 'SEED-USAGE-0003', 'VIDEO', 'videos/generations', 'doubao-seedance-2.0', 200,
        86000, 0, 0, 0, 1, 6.200000, 8.400000, 120.000000, 2, NULL,
        DATE_SUB(NOW(), INTERVAL 1 DAY), 0),
       (4, 1, 'SEED-USAGE-0004', 'MUSIC', 'music/generations', 'suno-v6', 200,
        22000, 0, 0, 0, 1, 0.400000, 0.560000, 119.440000, 2, NULL,
        DATE_SUB(NOW(), INTERVAL 2 DAY), 0),
       (5, 1, 'SEED-USAGE-0005', 'CHAT', 'chat/completions', 'deepseek-v4-pro', 500,
        900, 0, 0, 0, 0, 0.020000, 0.000000, 119.440000, 1, 'upstream timeout',
        DATE_SUB(NOW(), INTERVAL 2 DAY), 0),
       (6, 2, 'SEED-USAGE-0006', 'CHAT', 'chat/completions', 'gpt-4o', 200,
        1100, 800, 260, 0, 0, 0.300000, 0.500000, 49.500000, 1, NULL,
        DATE_SUB(NOW(), INTERVAL 1 DAY), 0),
       (7, 2, 'SEED-USAGE-0007', 'IMAGE', 'images/generations', 'doubao-seedream-5.0-lite', 200,
        5100, 0, 0, 0, 1, 0.250000, 0.370000, 49.130000, 1, NULL,
        DATE_SUB(NOW(), INTERVAL 3 DAY), 0),
       (8, 2, 'SEED-USAGE-0008', 'VIDEO', 'videos/generations', 'kling-v2.5-turbo', 500,
        12000, 0, 0, 0, 0, 0.000000, 0.000000, 49.130000, 2, 'content policy rejected',
        DATE_SUB(NOW(), INTERVAL 4 DAY), 0),
       (9, 1, 'SEED-USAGE-0009', 'CHAT', 'responses', 'gpt-4o-mini', 200,
        450, 150, 60, 30, 0, 0.020000, 0.040000, 119.400000, 1, NULL,
        DATE_SUB(NOW(), INTERVAL 5 DAY), 0),
       (10, 2, 'SEED-USAGE-0010', 'MUSIC', 'music/generations', 'udio-v3', 200,
        18000, 0, 0, 0, 1, 0.300000, 0.450000, 48.680000, 2, NULL,
        DATE_SUB(NOW(), INTERVAL 6 DAY), 0);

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

INSERT IGNORE INTO model_catalog (model_key, name, app_key, vendor, provider, category, capabilities,
                                  unit, price, multiplier, context, default_temp, max_output, sort,
                                  description, recommended, enabled, deleted)
VALUES ('gpt-6-astra', 'GPT-6 Astra', 'chatgpt', 'OpenAI', 'OpenAI', 'chat', '推理,长上下文,视觉',
        '1K tokens', 0.020000, 1.00, '200K', 0.7, 8192, 1, '复杂项目深度推理，适合长文档与多步骤任务。', 1, 1, 0),
       ('gpt-6-luna', 'GPT-6 Luna', 'chatgpt', 'OpenAI', 'OpenAI', 'chat', '快速,通用',
        '1K tokens', 0.004000, 1.00, '128K', 0.7, 8192, 2, '快速对话与日常编程，成本低。', 0, 1, 0),
       ('claude-opus-5', 'Claude Opus 5.5', 'claude', 'Anthropic', 'Anthropic', 'chat', '推理,代码,长上下文',
        '1K tokens', 0.030000, 1.20, '200K', 0.7, 8192, 3, '长程智能体与复杂代码任务表现稳定。', 1, 1, 0),
       ('gemini-3-pro', 'Gemini 3.1 Pro', 'gemini', 'Google', 'Google', 'chat', '视觉,长上下文,多模态',
        '1K tokens', 0.012000, 1.00, '1M', 0.7, 8192, 4, '超长上下文与多模态理解。', 0, 1, 0),
       ('deepseek-v4-pro', 'DeepSeek V4 Pro', 'deepseek', 'DeepSeek', 'DeepSeek', 'chat', '推理,中文,低成本',
        '1K tokens', 0.002000, 1.00, '128K', 0.7, 8192, 5, '中文理解与数学推理，性价比高。', 1, 1, 0),
       ('kimi-k3', 'Kimi K3', 'kimi', 'Moonshot', 'Moonshot', 'chat', '长上下文,中文,文档',
        '1K tokens', 0.003000, 1.00, '256K', 0.7, 8192, 6, '长文档解析与资料整理。', 0, 1, 0),
       ('qwen-4-max', 'Qwen 4 Max', 'qwen', '阿里云', '阿里云百炼', 'chat', '中文,工具调用',
        '1K tokens', 0.004000, 1.00, '128K', 0.7, 8192, 7, '中文场景与函数调用。', 0, 1, 0),
       ('grok-4', 'Grok 4', 'grok', 'xAI', 'OpenAI', 'chat', '推理,实时信息',
        '1K tokens', 0.010000, 1.00, '128K', 0.7, 8192, 8, '结合实时信息的推理与问答。', 0, 0, 0),
       ('nano-banana', 'nano-banana', 'nanobanana', 'Google', 'Google', 'image', '图像生成,文字渲染,参考图',
        '张', 0.140000, 1.00, '—', 0.7, 8192, 9, '文字排版准确，适合海报与商品图。', 1, 1, 0),
       ('seedream-5', 'doubao-seedream-5.0-lite', 'seedream', '字节跳动', '火山引擎', 'image', '图像生成,中文提示词',
        '张', 0.370000, 1.00, '—', 0.7, 8192, 10, '中文提示词理解好，出图稳定。', 0, 1, 0),
       ('flux-1-1-pro', 'Flux 1.1 Pro', 'flux', 'Black Forest Labs', '硅基流动', 'image', '图像生成,写实',
        '张', 0.080000, 1.00, '—', 0.7, 8192, 11, '写实风格与摄影质感。', 0, 1, 0),
       ('midjourney-v7', 'Midjourney v7', 'midjourney', 'Midjourney', 'Midjourney', 'image', '图像生成,风格化',
        '张', 0.220000, 1.00, '—', 0.7, 8192, 12, '强风格化插画与概念图。', 0, 0, 0),
       ('seedance-2', 'doubao-seedance-2.0', 'seedance', '字节跳动', '火山引擎', 'video', '文生视频,图生视频',
        '5s', 8.400000, 1.00, '—', 0.7, 8192, 13, '画面稳定的短视频生成。', 1, 1, 0),
       ('kling-2-5', 'Kling v2.5-Turbo', 'kling', '快手', '火山引擎', 'video', '文生视频,运动控制',
        '5s', 2.100000, 1.00, '—', 0.7, 8192, 14, '运动幅度大，出片快。', 0, 1, 0),
       ('sora-2', 'Sora 2', 'sora', 'OpenAI', 'OpenAI', 'video', '文生视频,长镜头',
        '10s', 4.200000, 1.00, '—', 0.7, 8192, 15, '长镜头与物理一致性更好。', 0, 0, 0),
       ('suno-v6', 'Suno v6', 'suno', 'Suno', 'Suno', 'music', '音乐生成,人声',
        '首', 0.560000, 1.00, '—', 0.7, 8192, 16, '从提示词生成完整歌曲与人声。', 1, 1, 0),
       ('producer-2', 'FUZZ-2.0 Pro', 'producer', 'Producer', 'Suno', 'music', '编曲,分轨',
        '首', 0.580000, 1.00, '—', 0.7, 8192, 17, '编曲与分轨导出。', 0, 1, 0);

-- 计费规则种子：target 用 CHAT 通用键，model_key 与 model_catalog 对齐，网关按此命中扣费。
-- 对话类录入输入/输出/缓存输入三档售价与输入/输出两档成本；非对话类用 input 单价表示单次售价。
INSERT IGNORE INTO billing_rule (category, target, model, model_key, unit, price_in, price_out,
                                 price_cached_in, cost_in, cost_out, multiplier, enabled, deleted)
VALUES
       ('对话', 'CHAT', 'GPT-6 Luna', 'gpt-6-luna', '1K tokens', 0.020000, 0.060000, 0.010000, 0.010000, 0.030000, 1.00, 1, 0),
       ('对话', 'CHAT', 'Claude Opus 5.5', 'claude-opus-5', '1K tokens', 0.030000, 0.090000, 0.015000, 0.015000, 0.045000, 1.00, 1, 0),
       ('对话', 'CHAT', 'Gemini 3.1 Pro', 'gemini-3-pro', '1K tokens', 0.015000, 0.045000, 0.008000, 0.008000, 0.022000, 1.00, 1, 0),
       ('对话', 'CHAT', 'DeepSeek V4 Pro', 'deepseek-v4-pro', '1K tokens', 0.004000, 0.012000, 0.002000, 0.002000, 0.006000, 1.00, 1, 0),
       ('对话', 'CHAT', 'Kimi K3', 'kimi-k3', '1K tokens', 0.003000, 0.009000, 0.001500, 0.001500, 0.004500, 1.00, 1, 0),
       ('图片', 'CHAT', 'nano-banana', 'nano-banana', '张', 0.140000, 0, 0, 0.100000, 0, 1.00, 1, 0),
       ('音乐', 'CHAT', 'Suno v6', 'suno-v6', '首', 0.560000, 0, 0, 0.400000, 0, 1.00, 1, 0);
