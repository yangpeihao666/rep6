#!/bin/bash
# 五系统本地联调启动（脱敏整理版）：H2 Oracle 兼容模式 + 各系统本地登录
# Kafka/OIDC 默认关，事件走各系统模拟入口同一处理链；Keycloak SSO 单独启动验证。
# 前置：五系统已 mvn package；H2 jar 自行下载（不入仓库）。
# 用法示例：
#   export JAVA_HOME=/path/to/jdk17 H2_JAR=/path/to/h2.jar
#   export WORKSPACE_ROOT=$HOME/workspace   # 五系统同级目录的父目录
#   bash start-all.sh
# 演示密钥仅本地联调，勿用于真实环境；可用同名环境变量覆盖。
set -u
cd "$(dirname "$0")"
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/java}"; JAVA="${JAVA:-java}"
H2_JAR="${H2_JAR:?请设置 H2_JAR 指向本地 h2.jar}"
WORKSPACE_ROOT="${WORKSPACE_ROOT:-$(cd ../../.. && pwd)}"
DEMO_SECRET="${DEMO_SECRET:-integration-test-demo-secret-change-me}"
mkdir -p logs run db
nohup "$JAVA" -Xmx128m -cp "$H2_JAR" org.h2.tools.Server -tcp -tcpPort 9092 -tcpAllowOthers -baseDir ./db -ifNotExists > logs/h2.log 2>&1 &
echo $! > run/h2.pid; sleep 2
start() { # name jar port dbname extra-env...
  local name=$1 jar=$2 port=$3 db=$4; shift 4
  env "$@" nohup "$JAVA" -Xmx256m -cp "$jar:$H2_JAR" -Dloader.path="$H2_JAR" \
    org.springframework.boot.loader.PropertiesLauncher --spring.main.allow-circular-references=true \
    --server.port=$port \
    --spring.datasource.url="jdbc:h2:$PWD/db/$db;MODE=Oracle;NON_KEYWORDS=VALUE,MONTH,USER,KEY,DATE,TIME,TIMESTAMP" \
    --spring.datasource.driver-class-name=org.h2.Driver \
    --spring.datasource.username=sa --spring.datasource.password= \
    --spring.datasource.druid.url="jdbc:h2:$PWD/db/$db;MODE=Oracle;NON_KEYWORDS=VALUE,MONTH,USER,KEY,DATE,TIME,TIMESTAMP" \
    --spring.datasource.druid.driver-class-name=org.h2.Driver --spring.datasource.druid.username=sa --spring.datasource.druid.password= \
    > logs/$name.log 2>&1 &
  echo $! > run/$name.pid; echo "$name pid $! port $port"
}
start ordering "$WORKSPACE_ROOT/sky-take-out/sky-server/target/sky-server-1.0-SNAPSHOT.jar" 8080 ordering \
  ORACLE_PASSWORD="${ORACLE_PASSWORD:-demo}" SKY_INTEGRATION_HMAC_SECRET="${SKY_INTEGRATION_HMAC_SECRET:-$DEMO_SECRET}"
start erp "$WORKSPACE_ROOT/sky-supply-erp/target/sky-supply-erp-1.0-SNAPSHOT.jar" 8081 erp \
  ERP_JWT_SECRET="${ERP_JWT_SECRET:-$DEMO_SECRET}" ERP_ADMIN_PASSWORD="${ERP_ADMIN_PASSWORD:-Demo@12345}" \
  ERP_SYNC_HMAC_SECRET="${ERP_SYNC_HMAC_SECRET:-$DEMO_SECRET}"
# 财务是 WAR 包，单独启动（WarLauncher）
FINANCE_JWT_SECRET="${FINANCE_JWT_SECRET:-$DEMO_SECRET}" nohup "$JAVA" -Xmx256m \
  -cp "$WORKSPACE_ROOT/sky-finance/target/sky-finance-1.0-SNAPSHOT.war:$H2_JAR" -Dloader.path="$H2_JAR" \
  org.springframework.boot.loader.WarLauncher --server.port=8082 --spring.main.allow-circular-references=true \
  --spring.datasource.url="jdbc:h2:$PWD/db/finance;MODE=Oracle;NON_KEYWORDS=VALUE,MONTH,USER,KEY,DATE,TIME,TIMESTAMP" \
  --spring.datasource.driver-class-name=org.h2.Driver --spring.datasource.username=sa --spring.datasource.password= \
  --spring.datasource.druid.url="jdbc:h2:$PWD/db/finance;MODE=Oracle;NON_KEYWORDS=VALUE,MONTH,USER,KEY,DATE,TIME,TIMESTAMP" \
  --spring.datasource.druid.driver-class-name=org.h2.Driver --spring.datasource.druid.username=sa --spring.datasource.druid.password= \
  > logs/finance.log 2>&1 & echo $! > run/finance.pid; echo "finance pid $! port 8082"
start portal "$WORKSPACE_ROOT/sky-portal/backend/target/sky-portal-backend-1.0.0.jar" 8083 portal \
  PORTAL_OIDC_ENABLED=false PORTAL_DEMO_ENABLED=true
start mes "$WORKSPACE_ROOT/sky-mes/target/sky-mes-1.0-SNAPSHOT.jar" 8084 mes \
  MES_JWT_SECRET="${MES_JWT_SECRET:-$DEMO_SECRET}"
