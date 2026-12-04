#!/usr/bin/env bash
# 单容器启动编排：mysqld -> 建库建账号 -> redis-server -> 后端 JVM
#
# 说明：
#   - mysqld / redis-server 只监听 127.0.0.1，不对外暴露端口；
#   - 表结构由 Spring Boot 的 spring.sql.init 执行 classpath:db/schema.sql（幂等），
#     演示数据仅在 INIT_DEMO_USER=true 时才通过 classpath:db/data.sql 写入；
#   - 最后 exec java，让 JVM 成为 PID 1，能正常接收云托管的 SIGTERM 优雅停机。

set -euo pipefail

BOOT_FILE="${BOOT_FILE:-/tmp/boot.txt}"

# 同时写容器 stdout 与 /tmp/boot.txt：后者由 nginx 的 /__boot 暴露，
# 云托管 CLI 取不到容器 stdout 时可以靠它判断卡在哪一步。
log() {
    printf '[allinone] %s\n' "$*"
    printf '%s %s\n' "$(date +%H:%M:%S)" "$*" >>"$BOOT_FILE" 2>/dev/null || true
    chmod 644 "$BOOT_FILE" 2>/dev/null || true
}

DATA_DIR="${DATA_DIR:-/data}"
MYSQL_DATA_DIR="${MYSQL_DATA_DIR:-$DATA_DIR/mysql}"
REDIS_DATA_DIR="${REDIS_DATA_DIR:-$DATA_DIR/redis}"
MYSQL_DATABASE="${MYSQL_DATABASE:-lingxi}"
MYSQL_USER="${MYSQL_USER:-lingxi}"
MYSQL_PASSWORD="${MYSQL_PASSWORD:-}"
REDIS_PASSWORD="${REDIS_PASSWORD:-}"
INIT_DEMO_USER="${INIT_DEMO_USER:-false}"
MYSQL_SOCKET="${MYSQL_SOCKET:-/tmp/mysqld.sock}"

if [ -z "$MYSQL_PASSWORD" ]; then
    log "缺少 MYSQL_PASSWORD，拒绝启动"
    exit 1
fi
if [ -z "$REDIS_PASSWORD" ]; then
    log "缺少 REDIS_PASSWORD，拒绝启动"
    exit 1
fi

# 单引号转义，避免口令里的 ' 破坏 SQL
sql_escape() { printf '%s' "$1" | sed "s/'/''/g"; }
MYSQL_PASSWORD_SQL="$(sql_escape "$MYSQL_PASSWORD")"

mkdir -p "$MYSQL_DATA_DIR" "$REDIS_DATA_DIR"

# ---------- 前置 nginx ----------
# 云托管探针的 InitialDelaySeconds 只有 2 秒，MySQL 初始化 + Spring 启动不可能赶上；
# nginx 先占住 8080 让探针立刻通过，应用随后在 8081 起好再被反代。
log "启动前置 nginx（监听 8080，转发到 8081）"
nginx || { log "nginx 启动失败"; exit 1; }

# ---------- MySQL ----------
if [ ! -d "$MYSQL_DATA_DIR/mysql" ]; then
    log "初始化 MySQL 数据目录：$MYSQL_DATA_DIR"
    if ! mysqld --no-defaults --initialize-insecure --user=root \
        --basedir=/usr --datadir="$MYSQL_DATA_DIR" >/tmp/mysql-init.log 2>&1; then
        log "MySQL 初始化失败"
        tail -n 60 /tmp/mysql-init.log || true
        exit 1
    fi
fi

log "启动 mysqld"
mysqld --no-defaults --user=root --basedir=/usr \
    --datadir="$MYSQL_DATA_DIR" \
    --socket="$MYSQL_SOCKET" \
    --pid-file=/tmp/mysqld.pid \
    --port=3306 --bind-address=127.0.0.1 --mysqlx=0 \
    --skip-name-resolve \
    --character-set-server=utf8mb4 --collation-server=utf8mb4_general_ci \
    --default-time-zone=+08:00 \
    --max-connections=50 \
    --performance-schema=OFF \
    --innodb-buffer-pool-size=128M \
    --innodb-log-buffer-size=16M \
    --innodb-flush-log-at-trx-commit=2 \
    >/tmp/mysqld.out 2>&1 &
MYSQL_PID=$!

mysql_ready=0
for _ in $(seq 1 60); do
    if mysqladmin --no-defaults --socket="$MYSQL_SOCKET" -uroot ping >/dev/null 2>&1; then
        mysql_ready=1
        break
    fi
    if ! kill -0 "$MYSQL_PID" 2>/dev/null; then
        log "mysqld 已退出，无法继续"
        tail -n 80 /tmp/mysqld.out || true
        exit 1
    fi
    sleep 2
done

if [ "$mysql_ready" -ne 1 ]; then
    log "mysqld 120 秒内未就绪"
    tail -n 80 /tmp/mysqld.out || true
    exit 1
fi

log "初始化数据库 $MYSQL_DATABASE 与账号 $MYSQL_USER"
mysql --no-defaults --socket="$MYSQL_SOCKET" -uroot <<SQL
CREATE DATABASE IF NOT EXISTS ${MYSQL_DATABASE}
    DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
CREATE USER IF NOT EXISTS '${MYSQL_USER}'@'%' IDENTIFIED BY '${MYSQL_PASSWORD_SQL}';
ALTER USER '${MYSQL_USER}'@'%' IDENTIFIED BY '${MYSQL_PASSWORD_SQL}';
GRANT ALL PRIVILEGES ON ${MYSQL_DATABASE}.* TO '${MYSQL_USER}'@'%';
FLUSH PRIVILEGES;
SQL

# ---------- Redis ----------
log "启动 redis-server"
redis-server \
    --port 6379 \
    --bind 127.0.0.1 \
    --dir "$REDIS_DATA_DIR" \
    --appendonly yes \
    --requirepass "$REDIS_PASSWORD" \
    --maxmemory 64mb \
    --maxmemory-policy noeviction \
    --daemonize no \
    >/tmp/redis.out 2>&1 &

redis_ready=0
for _ in $(seq 1 30); do
    if redis-cli --no-auth-warning -h 127.0.0.1 -p 6379 -a "$REDIS_PASSWORD" ping 2>/dev/null | grep -q PONG; then
        redis_ready=1
        break
    fi
    sleep 1
done

if [ "$redis_ready" -ne 1 ]; then
    log "redis-server 未就绪"
    tail -n 60 /tmp/redis.out || true
    exit 1
fi

# ---------- 后端 ----------
# 表结构始终由 schema.sql 保证（CREATE TABLE IF NOT EXISTS，幂等）
export SPRING_SQL_INIT_MODE="${SPRING_SQL_INIT_MODE:-always}"
export SPRING_SQL_INIT_ENCODING="${SPRING_SQL_INIT_ENCODING:-UTF-8}"
export SPRING_SQL_INIT_SCHEMA_LOCATIONS="${SPRING_SQL_INIT_SCHEMA_LOCATIONS:-classpath:db/schema.sql}"

if [ "$INIT_DEMO_USER" = "true" ]; then
    log "INIT_DEMO_USER=true：写入演示数据（含演示管理员账号）"
    export SPRING_SQL_INIT_DATA_LOCATIONS="${SPRING_SQL_INIT_DATA_LOCATIONS:-classpath:db/data.sql}"
else
    unset SPRING_SQL_INIT_DATA_LOCATIONS
fi

log "启动后端（profile=${SPRING_PROFILES_ACTIVE:-prod}，端口 8081）"
# 输出同时落到 /tmp/app.log：云托管 CLI 取不到容器 stdout，排障只能靠 /__log
: >/tmp/app.log
chmod 644 /tmp/app.log 2>/dev/null || true

# --server.port 作为命令行参数优先级最高，确保不会被 application.yml 的 8080 覆盖
# （8080 已被前置 nginx 占用，冲突会导致应用直接启动失败）
# shellcheck disable=SC2086
java ${JAVA_OPTS:-} -Djava.security.egd=file:/dev/./urandom \
    -jar /app/app.jar --server.port=8081 >>/tmp/app.log 2>&1 &
JAVA_PID=$!

set +e
wait "$JAVA_PID"
JAVA_EXIT=$?
set -e
log "后端进程已退出，退出码=$JAVA_EXIT"

# 137/143 分别对应 SIGKILL（多为内存超限）/ SIGTERM
if [ "$JAVA_EXIT" -eq 137 ] || [ "$JAVA_EXIT" -eq 9 ]; then
    log "疑似被 OOM 杀掉：请上调实例内存"
fi

if [ "${HOLD_ON_EXIT:-false}" = "true" ]; then
    log "HOLD_ON_EXIT=true：保持容器存活以便通过 /__log 读取错误日志"
    exec sleep infinity
fi

exit "$JAVA_EXIT"
