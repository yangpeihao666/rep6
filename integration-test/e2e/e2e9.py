# 五系统联调验收脚本（2026-12-27 实跑版，脱敏整理）
# 演示口令 Demo@12345 / Mes@123456 仅本地联调种子账号，上线必改；勿用于任何真实环境。
# 状态文件（e2e-state*.json / e2e-log.json）写在当前目录，已 gitignore；重复跑需换事件 ID 或重置测试库。
import requests,json
S=requests.Session(); S.trust_env=False
for name,url in [('demo-login','http://127.0.0.1:8083/api/auth/demo-login?role=group-admin'),
 ('me','http://127.0.0.1:8083/api/me'),('cards','http://127.0.0.1:8083/api/portal/cards'),
 ('todos','http://127.0.0.1:8083/api/portal/todos')]:
    r=S.get(url,timeout=60); print(name,r.status_code,r.text[:900])
