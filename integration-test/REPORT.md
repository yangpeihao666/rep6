# 五系统本地联调报告（2026-12-27）

## 结论
五系统在本机全部真实启动并用 HTTP 跑通端到端业务链 a–f（Kafka 用各系统模拟事件入口走同一处理链，明确标注；Keycloak 真实启动并完成授权码登录）。联调脚本与本报告已随各系统仓库 integration-test/ 目录归档。发现并最小修复 7 类 bug（见下），相关单测回归通过。

## 环境
- Ubuntu 24.04，8GB 内存，1.5 CPU。无 docker/java/mvn 在 PATH。
- 使用 Temurin JDK 17、Maven 3.9.9、H2 2.2.224、Keycloak 26.0.7（本地工具目录，不入仓库）。
- Maven 依赖经本地离线仓库补齐后离线构建（本地 settings 含环境凭据，不入仓库）。
- 数据库替代：H2 Oracle 兼容模式文件库（每系统独占，`db/*.mv.db`），schema 经 `adapt-schema.py` 适配（剥离 Oracle 函数唯一索引 CASE、NON_KEYWORDS）。
  与生产 Oracle 差异：函数索引不验、锁/类型/PLSQL/优化器/错误码不验、VARCHAR2(4000) 字节限不验、NVL/HAVING 等个别语法 H2 更严（ERP 待办低库存查询 H2 报错、Oracle 合法）。
- Kafka：无环境，全部用模拟事件入口（ERP `/api/integration/simulate-event`、MES `/api/integration/simulate`、财务 `/api/integration/simulate`、订货 POS 模拟上报），走同一处理链；broker/序列化/offset/重试未验。
- 启动：`start-all.sh`（五 JVM 各 -Xmx256m，端口 8080–8084；ERP/MES 需 `--spring.main.allow-circular-references=true`，见 bug 6）。Keycloak standalone 8180 `/auth`，导入 realm `sky-group`。
- 注意：`localhost` 在本机先解析 IPv6 导致 Tomcat/Keycloak 连接挂起，脚本统一用 127.0.0.1，门户 JVM 加 `-Djava.net.preferIPv4Stack=true`。

## 测试数据
各系统种子 + 补充：订货 7 个演示账号（`seed-ordering.py/sql`，口令 Demo@12345）、ERP 补齐订货品目物料与中央仓库存（`seed-erp-fix.sql`，已同步进 ERP schema 种子）、ERP 审批人、财务付款审批/出纳账号、财务供应商 SUP-FRESH。验收脚本 `e2e.py`–`e2e10.py` 按段执行（非完全幂等：事件 ID 固定，重复跑需换 ID 或重置 db/）。

## 端到端断言结果
a. POS 日结：SH001 鸡胸肉饭 120 份、含税 3360、未税 3169.81、税 190.19，closingVersion=1；销售分析汇总有数（近14天含税 35695.68）；理论耗料出数（鸡胸肉理论 15.12kg 等，超阈值预警）。
b. 订货单 REQ20261227000002（大米25kg/鸡胸肉10kg/酱料20袋/油1桶，总额 723）创建→提交→店长审批 APPROVED；事件喂 ERP 生成拣货单 PK20261227101447955、FEFO 预留、拣货→发货、Outbox REQUISITION_SHIPPED；MES 汇总半成品需求（种子需求 200kg + 订货酱料需求）。
c. MES 计划 PLN-20261228-72268（200kg）审批→下达拆 2 工单；工单 1008 投料四原料→5 工序报工（CCP 炒制/冷却超限拦截+报警实测）→质检 PASS→完工良品95/不良3/损耗2、实际成本 1076.1、批次 B20261228-SEMI-SAUCE-001-01 谱系可查；事件喂 ERP 半成品 190 袋入库、原料扣减（酱油/油/盐成功，蔬菜因重复扣减库存不足被正确拦截）。
d. ERP 采购申请→他人审批（自批被拒）→PO20261227101957174 鸡胸肉 50kg×18=900→收货 GR20261227101958915；财务暂估凭证 V202612-0002 金额 900；发票 INV-IT-001 含税 990/税 90 三单匹配 MATCHED「三单一致」、正式应付 990；付款申请→审批→出纳支付三分离，PAY-000001 PAID，应付余额清零。
e. 门店拣货→发货→收货确认 RECEIVED 实收 723；财务内部调拨凭证 723、内部应收余额 723；POS 营业额凭证含税 3360/未税 3169.81/税 190.19；门店损益 revenueSource=POS、营业额 3169.81、食材成本 10723（含种子演示成本，原价率被种子数据放大，仅验链路）。
f. 门户演示模式：四业务系统卡片（订货/ERP/MES/财务）+ 待办降级 unavailable；Keycloak 真实 SSO：授权码+PKCE 登录 admin 成功，userinfo 含 regionCode/costCenter，门户回调建会话、roles=[group-admin]、四卡片齐全；MES 开 OIDC 后待办聚合直调成功（total=5，含 CCP 报警 2）。ERP 待办因 H2 语法差异报错（Oracle 合法），订货/财务 OIDC 待办未开开关未验。

## Bug 修复清单（已于 2026-12-27 推送各仓库）
1. MES schema 事件 ID 列 NUMBER(19) 与 Java String 不符（种子插入即失败）：`sky-mes/docs/schema.sql` 5 列改 VARCHAR2(128)。
2. 订货临时单号 TMP+UUID 35 字符超 VARCHAR2(32)（建订货单/退货必挂，Oracle 同样）：`GroupRequisitionServiceImpl.java` 两处截断 29。
3. ERP 种子品目编码 ITEM-* 与订货 ING-* 对不齐、缺 7 个物料/中央仓库存、酱料单位 kg 与订货袋不符：`sky-supply-erp/docs/schema.sql` 对齐编码、补物料批次、酱料改袋/500g；前端模拟样本同步。
4. MES 未完成工序可送检绕过 CCP：`WorkOrderService.submitQuality` 加全工序完成校验；单测同步补报工。
5. 财务异常队列 error_message 超 1024 掩盖原错误：`IntegrationService.recordException` 截断 1000。
6. ERP/MES PageHelper 循环依赖启动失败（订货已有 allow-circular-references）：本次启动脚本加参数绕过，未改产品配置——建议产品侧加同配置或拆环，待确认。
7. Keycloak realm 无 realm-roles mapper，id_token 无角色导致门户 roles=[]、卡片全空：`sky-portal/keycloak/sky-group-realm.json` 五 client 加 mapper（存量环境需删 realm 重导）。
另：MES 品目 SEM-SAUSE 未映射半成品 SEMI-SAUCE-001（需求生成无工艺工单），未修，记录待办。

## 单测回归
MES 14/14、财务 50/50、ERP 全部通过、订货相关组测试通过（离线 Maven）。

## 未验项
真实 Oracle、Kafka 传输、订货/财务 OIDC 待办、ERP 待办（H2 语法）、前端页面（仅后端 HTTP）、Redis/OSS/支付渠道、MES 品目映射（bug 备注）。

## 清理
联调后停全部 JVM 与 Keycloak（run/*.pid），端口 8080–8084/8180 释放；db/ 与 logs/ 保留供复查。
