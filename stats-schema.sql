-- PU++ 客户端统计（Android 团队版匿名统计）D1 表结构
-- 执行：wrangler d1 execute pu-stats --remote --file=stats-schema.sql

-- 每台匿名设备最近一次上报的信息（不含账号、token、学号、姓名）
CREATE TABLE IF NOT EXISTS devices (
  device_id TEXT PRIMARY KEY,          -- 客户端本地随机生成的 32 位十六进制 ID
  channel TEXT NOT NULL,               -- 渠道，目前只有 team-apk（Android 团队版）
  pkg TEXT NOT NULL DEFAULT '',        -- 应用包名
  version_name TEXT NOT NULL DEFAULT '',
  version_code INTEGER NOT NULL DEFAULT 0,
  android TEXT NOT NULL DEFAULT '',    -- Android 版本，如 15
  sdk INTEGER NOT NULL DEFAULT 0,      -- SDK / API 级别，如 35
  rom_name TEXT NOT NULL DEFAULT '',   -- ROM 名称，如 HyperOS / OriginOS / ColorOS
  rom_ver TEXT NOT NULL DEFAULT '',    -- ROM 版本，如 2.0
  first_seen INTEGER NOT NULL,         -- 首次上报时间（毫秒时间戳）
  last_seen INTEGER NOT NULL,          -- 最近一次上报时间（毫秒时间戳）
  first_date TEXT NOT NULL             -- 首次上报日期（Asia/Shanghai，YYYY-MM-DD）
);
CREATE INDEX IF NOT EXISTS idx_devices_channel_first ON devices(channel, first_date);

-- 每台设备每天的请求计数（增量累加）
CREATE TABLE IF NOT EXISTS daily (
  date TEXT NOT NULL,                  -- Asia/Shanghai 日期 YYYY-MM-DD
  device_id TEXT NOT NULL,
  channel TEXT NOT NULL,
  requests INTEGER NOT NULL DEFAULT 0,
  server_errors INTEGER NOT NULL DEFAULT 0,
  client_errors INTEGER NOT NULL DEFAULT 0,
  updated_at INTEGER NOT NULL,
  PRIMARY KEY (date, device_id, channel)
);
CREATE INDEX IF NOT EXISTS idx_daily_channel_date ON daily(channel, date);
