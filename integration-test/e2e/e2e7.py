# 五系统联调验收脚本（2026-12-27 实跑版，脱敏整理）
# 演示口令 Demo@12345 / Mes@123456 仅本地联调种子账号，上线必改；勿用于任何真实环境。
# 状态文件（e2e-state*.json / e2e-log.json）写在当前目录，已 gitignore；重复跑需换事件 ID 或重置测试库。
import requests,json,datetime
S=requests.Session(); S.trust_env=False
def call(name,method,url,token=None,header='Authorization',**kw):
    h=kw.pop('headers',{})
    if token: h[header]=('Bearer '+token) if header=='Authorization' else token
    r=S.request(method,url,headers=h,timeout=60,**kw)
    try: b=r.json()
    except: b=r.text[:500]
    print(name,r.status_code,json.dumps(b,ensure_ascii=False)[:700],flush=True)
    return b
def fin_login(u): return call('fin login '+u,'POST','http://127.0.0.1:8082/api/auth/login',json={'username':u,'password':'Demo@12345'})['data']['token']
admin=fin_login('admin')
for u,role in [('fin_approver','PAYMENT_APPROVER'),('fin_payer','CASHIER')]:
    call('create '+u,'POST','http://127.0.0.1:8082/api/users',admin,json={'username':u,'password':'Demo@12345','displayName':u,'roleCode':role,'status':1})
approver=fin_login('fin_approver'); payer=fin_login('fin_payer')
today=datetime.date.today().isoformat()
b=call('payment create','POST','http://127.0.0.1:8082/api/payments',admin,json={'supplierCode':'SUP-FRESH','amount':990,'bankAccountId':1000,'plannedDate':today,'allocations':[{'payableId':1001,'amount':990}]})
pay=b['data']; pid=pay.get('id') if isinstance(pay,dict) else pay
call('payment approve','POST',f'http://127.0.0.1:8082/api/payments/{pid}/approve',approver,json={})
call('payment pay','POST',f'http://127.0.0.1:8082/api/payments/{pid}/pay',payer,json={})
call('payables final','GET','http://127.0.0.1:8082/api/payables',admin,params={'page':1,'pageSize':20})
