# 中央厨房 MES（sky-mes）

餐饮集团五系统之一：**中央厨房生产执行系统**（端口 8084）。管生产计划拆批、工单执行、
投料、工序/CCP、质检、半成品批次谱系与召回；不管配方主数据、库存账本和钱。

## 五系统架构

| 系统 | 端口 | 职责 | 与 MES 的关系 |
|---|---|---|---|
| 订货（苍穹外卖集团订货） | 8080 | 菜品/配方主数据、门店订货 | 发 `recipe-events`（RECIPE_PUBLISHED/DISABLED）同步半成品工艺基础；发 `requisition-events`（REQUISITION_APPROVED）汇总半成品需求 |
| ERP（供应链） | 8081 | 中央仓 WH-CENTRAL 批次库存、采购 | 消费 MES `production-events`：WORK_ORDER_COMPLETED 入库、MATERIAL_CONSUMED 扣原料、QUALITY_FAILED 知悉损耗 |
| 财务 | 8082 | 账务/成本核算（Java 11） | 消费 production-events 成本字段（标准/实际成本） |
| 门户 | 8083 | Keycloak realm `sky-group` SSO、待办聚合 | MES 提供 `GET /api/portal/todos`；OIDC 角色映射 production-manager/operator/quality/group-admin/executive-readonly |
| **MES（本系统）** | **8084** | **中央厨房生产执行** | — |

关键编码：半成品 `SEMI-SAUCE-001` 中央厨房秘制酱料（品目 `SEM-SAUSE`），
原料 `SEA-SOY` 酱油 / `ING-OIL` 食用油 / `SEA-SALT` 食盐 / `ING-VEG` 蔬菜，门店 `SH001`。

## 技术选型

- **Java 17** + Spring Boot 2.7.3 + MyBatis（注解 Mapper）+ Oracle + Druid。
  为什么 17 而财务是 11：MES 为新建系统无历史包袱，取 LTS 17 与订货/ERP 一致便于同机联调；
  财务 Java 11 是其既有选型（JSP/JSTL 栈），两系统只经事件/HTTP 交互，JDK 版本互不影响。
- 本地 JWT 登录保留（PBKDF2 密码哈希），OIDC 开关默认关（`MES_OIDC_ENABLED`），
  开启后手写 JWKS RS256 验签（iss/exp/aud/签名真实校验，同 ERP 口径），
  有效角色 = 本地 ∩ 令牌，未建档拒绝。
- Kafka 可选默认关（`MES_KAFKA_ENABLED`）：关时入站走 `/api/integration/simulate` 同一处理链，
  出站 Outbox 只落库；开时消费者/发布器装配。
- 统一响应信封 `{code,msg,data}`（1 成功 0 业务失败），中文注释。

## 启动

```bash
# 1) 建库（Oracle）：执行 docs/schema.sql（含种子与演示用户）
# 2) 环境变量（密钥不进仓库）
export MES_DB_URL=jdbc:oracle:thin:@localhost:1521/FREEPDB1
export MES_DB_USERNAME=sky_mes MES_DB_PASSWORD=<口令>
export MES_JWT_SECRET=<至少16字符长随机串>
# 可选：MES_ADMIN_USERNAME/MES_ADMIN_PASSWORD 首次初始化管理员
# 可选：MES_OIDC_ENABLED=true MES_OIDC_ISSUER_URI=http://localhost:8180/auth/realms/sky-group
# 可选：MES_KAFKA_ENABLED=true MES_KAFKA_BOOTSTRAP=localhost:9092
mvn spring-boot:run   # 或打包后 java -jar target/sky-mes-1.0-SNAPSHOT.jar
```

演示账号（种子，口令均为 `Mes@123456`，上线必改）：`admin` / `manager`（生产经理）/
`operator`（操作工）/ `quality`（质检）/ `readonly`（只读）。

## 演示闭环

1. `POST /api/auth/login` 以 manager 登录；
2. `POST /api/integration/simulate` 模拟门店请购：`{topic:"requisition-events",eventType:"REQUISITION_APPROVED",payload:{eventId:"demo-1",storeCode:"SH001",items:[{productCode:"SEMI-SAUCE-001",qty:200,unit:"kg"}]}}`；
3. `POST /api/plans/generate {productionDate,safetyStockQty:50,forecastQty:0}` 生成建议计划（250kg，负荷率/超载标记）；
4. `POST /api/plans/{id}/approve` → `POST /api/plans/{id}/release` 按单批 100kg 拆 3 张工单；
5. 工单：`release` → `feeding`（登记原料批次/供应商）→ `start-processing` →
   工序 `operations/{stepId}/start|complete`（炒制 CCP 温度 85–100℃，超限拦截+报警）→
   `submit-quality`；
6. quality 账号 `POST /api/quality/{id}/judge {result:"PASS",items:[...]}`；
7. `POST /api/work-orders/{id}/complete {goodQty,defectQty,lossQty}` 生成半成品批次+谱系，
   Outbox 落 WORK_ORDER_COMPLETED / MATERIAL_CONSUMED；
8. `GET /api/trace/batch/{batchNo}` 查谱系，`GET /api/trace/recall?batchNo=SOY-20261201` 正向召回；
9. `GET /api/dashboard`、`/api/reports/cost|oee|team`、`/api/portal/todos` 看板与报表。

## 测试

```bash
scripts/run-tests-offline.sh   # 离线：test-compile + 反射运行器（surefire 未缓存时等价替代）
mvn test                       # 有网环境
```

覆盖：拆批/产能负荷/状态机/投料差异/良品率/成本构成/CCP 拦截/谱系召回/事件幂等/
权限矩阵/OIDC 交集/服务层全流程（假 Mapper）。

## 文档

- `docs/schema.sql` 建表+种子
- `docs/设计说明.md` 工艺/状态机/追溯/事件契约/成本口径

> 五系统联调脚本与报告见 [integration-test/](integration-test/README.md)（2026-12-27 全链实跑归档）。
