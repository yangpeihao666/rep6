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
    print(name,r.status_code,json.dumps(b,ensure_ascii=False)[:800],flush=True)
    return b
def recs(b):
    d=b.get('data') if isinstance(b,dict) else None
    return d['records'] if isinstance(d,dict) and 'records' in d else d
erp=call('erp login','POST','http://127.0.0.1:8081/api/auth/login',json={'username':'admin','password':'Demo@12345'})['data']['token']
fin=call('finance login','POST','http://127.0.0.1:8082/api/auth/login',json={'username':'admin','password':'Demo@12345'})['data']['token']
# ERP 采购鸡胸肉 50kg
b=call('erp purchase req create','POST','http://127.0.0.1:8081/api/purchase/requisitions',erp,json={'warehouseId':1,'remark':'联调补货','details':[{'materialId':1,'supplierId':1,'qty':50}]})
prid=b['data'] if isinstance(b['data'],int) else b['data'].get('id')
call('erp purchase submit','POST',f'http://127.0.0.1:8081/api/purchase/requisitions/{prid}/submit',erp,json={})
call('erp create approver','POST','http://127.0.0.1:8081/api/auth/users',erp,json={'username':'approver','password':'Demo@12345','realName':'审批人','roleCode':'ADMIN','status':1})
erp2=call('erp approver login','POST','http://127.0.0.1:8081/api/auth/login',json={'username':'approver','password':'Demo@12345'})['data']['token']
call('erp purchase approve','POST',f'http://127.0.0.1:8081/api/purchase/requisitions/{prid}/approve',erp2,json={})
b=call('erp purchase orders','GET','http://127.0.0.1:8081/api/purchase/orders',erp,params={'page':1,'pageSize':10})
orders=recs(b); print('PO',orders)
po=orders[0]; poid=po.get('id') or po.get('ID')
b=call('erp po detail','GET',f'http://127.0.0.1:8081/api/purchase/orders/{poid}',erp)
details=b['data'].get('details') or b['data'].get('items') or []
print('PO DETAILS',details)
today=datetime.date.today(); exp=today+datetime.timedelta(days=30)
lines=[{'poDetailId':d.get('id') or d.get('ID'),'acceptedQty':d.get('qty') or d.get('QTY') or 50,'rejectedQty':0,'batchNo':'IT-CHICKEN-001','productionDate':today.isoformat(),'expiryDate':exp.isoformat()} for d in details]
b=call('erp receive','POST',f'http://127.0.0.1:8081/api/purchase/orders/{poid}/receive',erp,json={'remark':'联调收货','details':lines})
b=call('erp receipts','GET','http://127.0.0.1:8081/api/purchase/receipts',erp,params={'page':1,'pageSize':10})
print('RECEIPTS',recs(b))
json.dump({'poId':poid},open('e2e-state5.json','w'))
