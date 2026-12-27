# 中央厨房 MES（rep6） · 五系统联调归档

2026-12-27 五系统本地联调的脚本与报告，随本仓库归档。跨系统脚本五处全量放置：任一仓库 clone 下来都能看懂全链；本系统专属的 schema/种子只放本处。

## 本系统在全链中的角色
端口 8084。生产计划拆批、工单投料/CCP/质检/完工、批次谱系（e2e3.py、e2e3b.py 相关段）。

## 内容
- `REPORT.md`：联调全报告（环境、断言数字、7 类 bug 修复、未验项），五处相同。
- `start-all.sh`：五系统一键启动（H2 Oracle 兼容模式，脱敏整理版，路径走环境变量）。
- `e2e/`：端到端验收脚本 e2e.py–e2e10.py 按段执行（非完全幂等，重复跑换事件 ID 或重置 db/）。
- `adapt-schema.py`：Oracle schema 转 H2 适配工具。
- 本系统 H2 适配 schema 在 `h2-schema/`（1 个文件，由 adapt-schema.py 从生产 Oracle 脚本生成）。
- 本系统种子在主 schema 内，无单独种子脚本。

## 怎么跑
1. 五系统同级 clone 后各自 `mvn package`（财务为 WAR）。
2. 准备 JDK 17 与 H2 jar（不入仓库）：`export JAVA_HOME=... H2_JAR=... WORKSPACE_ROOT=<五系统父目录>`。
3. 建库：用 adapt-schema.py 生成各系统 H2 schema 后导入 `db/`（或直接用本目录 h2-schema/ 本系统部分，其余系统见各自仓库）。
4. `bash start-all.sh` 起五系统（8080–8084），日志在 logs/、pid 在 run/（均不入仓库）。
5. `cd e2e && python3 e2e.py` 起按段跑验收；演示口令仅本地种子账号，上线必改。

## 边界
真实 Oracle、Kafka 传输、Redis/支付未验，见 REPORT.md 未验项。演示密钥/口令勿用于真实环境。
