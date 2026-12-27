# 五系统联调验收脚本（2026-12-27 实跑版，脱敏整理）
# 演示口令 Demo@12345 / Mes@123456 仅本地联调种子账号，上线必改；勿用于任何真实环境。
# 状态文件（e2e-state*.json / e2e-log.json）写在当前目录，已 gitignore；重复跑需换事件 ID 或重置测试库。
import requests,json,datetime
S=requests.Session(); S.trust_env=False
def call(name,method,url,token=None,**kw):
    h=kw.pop('headers',{})
    if token: h['Authorization']='Bearer '+token
    r=S.request(method,url,headers=h,timeout=60,**kw)
    try: b=r.json()
    except: b=r.text[:400]
    print(name,r.status_code,json.dumps(b,ensure_ascii=False)[:800],flush=True)
    return b
def login(u):
    return call('mes login '+u,'POST','http://127.0.0.1:8084/api/auth/login',json={'username':u,'password':'Mes@123456'})['data']['token']
mgr=login('manager'); op=login('operator'); qa=login('quality')
today=datetime.date.today().isoformat(); tomorrow=(datetime.date.today()+datetime.timedelta(days=1)).isoformat()
b=call('mes simulate demand','POST','http://127.0.0.1:8084/api/integration/simulate',mgr,json={'topic':'requisition-events','eventType':'REQUISITION_APPROVED','payload':{'eventId':'it-mes-002','storeCode':'SH001','items':[{'productCode':'SEM-SAUSE','qty':20,'unit':'袋'}]}})
b=call('mes plans generate','POST','http://127.0.0.1:8084/api/plans/generate',mgr,json={'productionDate':tomorrow,'safetyStockQty':0,'forecastQty':0})
data=b['data'] or []; plans=data if isinstance(data,list) else []
print('PLANS',plans)
plan={'id':1002}
pid=plan['id']
call('mes plan approve','POST',f'http://127.0.0.1:8084/api/plans/{pid}/approve',mgr,json={})
b=call('mes plan release','POST',f'http://127.0.0.1:8084/api/plans/{pid}/release',mgr,json={})
b=call('mes work orders','GET','http://127.0.0.1:8084/api/work-orders',mgr,params={'page':1,'pageSize':20})
recs=b['data']['records'] if isinstance(b.get('data'),dict) else b['data']
print('WO',[(x.get('id'),x.get('workOrderNo'),x.get('status'),x.get('plannedQty')) for x in recs])
wo=[x for x in recs if x.get('status') in ('PENDING_RELEASE','RELEASED','DRAFT')][0]; wid=wo['id']
call('wo release','POST',f'http://127.0.0.1:8084/api/work-orders/{wid}/release',mgr,json={})
for it in [
 {'itemCode':'SEA-SOY','itemName':'生抽酱油','batchNo':'OPEN-CENTRAL-SOY','supplierCode':'SUP-GRAIN','supplierName':'丰年粮油','standardQty':55,'actualQty':55,'unit':'kg','unitCost':7},
 {'itemCode':'ING-OIL','itemName':'食用油','batchNo':'OPEN-CENTRAL-OIL','supplierCode':'SUP-GRAIN','supplierName':'丰年粮油','standardQty':20,'actualQty':20,'unit':'kg','unitCost':12},
 {'itemCode':'SEA-SALT','itemName':'精制盐','batchNo':'OPEN-CENTRAL-SALT','supplierCode':'SUP-GRAIN','supplierName':'丰年粮油','standardQty':5,'actualQty':5,'unit':'kg','unitCost':4},
 {'itemCode':'ING-VEG','itemName':'时令蔬菜','batchNo':'OPEN-CENTRAL-VEG','supplierCode':'SUP-FRESH','supplierName':'鲜达食品供应','standardQty':28,'actualQty':28,'unit':'kg','unitCost':1.2}]:
    call('wo feeding '+it['itemCode'],'POST',f'http://127.0.0.1:8084/api/work-orders/{wid}/feeding',op,json=it)
call('wo start-processing','POST',f'http://127.0.0.1:8084/api/work-orders/{wid}/start-processing',op,json={})
b=call('wo detail','GET',f'http://127.0.0.1:8084/api/work-orders/{wid}',op)
ops=b['data'].get('operations') or b['data'].get('steps') or []
print('OPS',ops)
for o in ops:
    sid=o.get('id') or o.get('stepId')
    call(f'op {sid} start','POST',f'http://127.0.0.1:8084/api/work-orders/{wid}/operations/{sid}/start',op,json={})
    call(f'op {sid} complete','POST',f'http://127.0.0.1:8084/api/work-orders/{wid}/operations/{sid}/complete',op,json={'measuredValue':90,'actualHours':0.5})
call('wo submit-quality','POST',f'http://127.0.0.1:8084/api/work-orders/{wid}/submit-quality',op,json={})
b=call('quality list','GET','http://127.0.0.1:8084/api/quality',qa,params={'page':1,'pageSize':20})
recs=b['data']['records'] if isinstance(b.get('data'),dict) else b['data']
print('QA',recs)
qid=[x for x in recs if x.get('workOrderId')==wid][-1]['id']
call('quality judge','POST',f'http://127.0.0.1:8084/api/quality/{qid}/judge',qa,json={'result':'PASS','items':[{'name':'盐分','standard':'3%','actual':'3.1%','passed':True}]})
planned=float(wo.get('plannedQty') or 20)
b=call('wo complete','POST',f'http://127.0.0.1:8084/api/work-orders/{wid}/complete',mgr,json={'goodQty':planned-1,'defectQty':0.5,'lossQty':0.5,'laborHours':2})
b=call('wo detail final','GET',f'http://127.0.0.1:8084/api/work-orders/{wid}',mgr)
batch=b['data'].get('batchNo')
print('BATCH',batch)
if batch:
    call('trace batch','GET',f'http://127.0.0.1:8084/api/trace/batch/{batch}',mgr)
json.dump({'planId':pid,'workOrderId':wid,'batchNo':batch},open('e2e-state3.json','w'))
