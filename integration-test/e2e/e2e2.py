# 五系统联调验收脚本（2026-12-27 实跑版，脱敏整理）
# 演示口令 Demo@12345 / Mes@123456 仅本地联调种子账号，上线必改；勿用于任何真实环境。
# 状态文件（e2e-state*.json / e2e-log.json）写在当前目录，已 gitignore；重复跑需换事件 ID 或重置测试库。
import requests,json,datetime,time
S=requests.Session(); S.trust_env=False
def call(name,method,url,token=None,header='Authorization',**kw):
    h=kw.pop('headers',{})
    if token: h[header]=token if header!='Authorization' else 'Bearer '+token
    r=S.request(method,url,headers=h,timeout=60,**kw)
    try: b=r.json()
    except: b=r.text[:400]
    print(name,r.status_code,json.dumps(b,ensure_ascii=False)[:700],flush=True)
    return b
# ordering detail
_,b=None,None
r=S.post('http://127.0.0.1:8080/admin/employee/login',json={'username':'hq_admin','password':'Demo@12345'},timeout=60)
hq=r.json()['data']['token']
state=json.load(open('e2e-state.json')); rid=state['requisitionId']
detail=call('ordering req detail','GET',f'http://127.0.0.1:8080/group/requisitions/{rid}',hq,header='token')['data']
items=[{'detailId':d['id'],'itemId':d['itemId'],'itemCode':d['itemCode'],'name':d['itemName'],'quantity':d['quantity'],'unit':d['orderUnit'],'unitPrice':str(d['unitPrice']),'amount':str(d['amount'])} for d in detail['items']]
print('ITEMS',items)
# erp login
erp=call('erp login','POST','http://127.0.0.1:8081/api/auth/login',json={'username':'admin','password':'Demo@12345'})['data']['token']
event={'contractVersion':3,'eventId':'it-req-approved-003','eventType':'REQUISITION_APPROVED','requisitionId':rid,
 'requisitionNumber':detail['requisitionNumber'],'storeId':1,'storeCode':'SH001','costCenter':'CC-SH001',
 'expectedDeliveryDate':detail['expectedDeliveryDate'],'deliveryShift':'MORNING','items':items,
 'occurredAt':datetime.datetime.now().isoformat()}
b=call('erp simulate approved','POST','http://127.0.0.1:8081/api/integration/simulate-event',erp,json={'eventJson':json.dumps(event)})
b=call('erp picking list','GET','http://127.0.0.1:8081/api/picking-orders',erp,params={'page':1,'pageSize':10})
recs=b['data']['records'] if isinstance(b.get('data'),dict) else b['data']
print('PICKING',[(x.get('ID'),x.get('STATUS'),x.get('REQUISITION_NUMBER')) for x in recs])
if recs:
    pid=recs[0].get('id') or recs[0].get('ID')
    call('erp picking detail','GET',f'http://127.0.0.1:8081/api/picking-orders/{pid}',erp)
    call('erp start picking','POST',f'http://127.0.0.1:8081/api/picking-orders/{pid}/start-picking',erp,json={})
    call('erp ship','POST',f'http://127.0.0.1:8081/api/picking-orders/{pid}/ship',erp,json={})
    call('erp outbox','GET','http://127.0.0.1:8081/api/integration/outbox',erp,params={'page':1,'pageSize':10})
    json.dump({'pickingId':pid},open('e2e-state2.json','w'))
