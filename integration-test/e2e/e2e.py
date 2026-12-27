# 五系统联调验收脚本（2026-12-27 实跑版，脱敏整理）
# 演示口令 Demo@12345 / Mes@123456 仅本地联调种子账号，上线必改；勿用于任何真实环境。
# 状态文件（e2e-state*.json / e2e-log.json）写在当前目录，已 gitignore；重复跑需换事件 ID 或重置测试库。
import requests,json,sys,datetime
S=requests.Session(); S.trust_env=False
LOG=[]
def call(name,method,url,token=None,header='token',**kw):
    h=kw.pop('headers',{})
    if token: h[header]=token
    r=S.request(method,url,headers=h,timeout=60,**kw)
    try: body=r.json()
    except: body=r.text[:500]
    LOG.append({'step':name,'method':method,'url':url,'status':r.status_code,'body':body})
    print(name,r.status_code,json.dumps(body,ensure_ascii=False)[:600],flush=True)
    return r,body
def login_order(user):
    _,b=call(f'ordering login {user}','POST','http://127.0.0.1:8080/admin/employee/login',json={'username':user,'password':'Demo@12345'})
    return b['data']['token']
hq=login_order('hq_admin'); buyer=login_order('sh001_buyer'); mgr=login_order('sh001_manager')
today=datetime.date.today().isoformat()
# POS 模拟上报（完整明细）
_,b=call('POS simulate','POST','http://127.0.0.1:8080/group/pos/simulate-report',hq,json={
 'batchNo':'IT-POS-001','storeCode':'SH001','businessDate':today,'guestCount':150,'orderCount':110,
 'cashAmount':672,'cardAmount':1008,'electronicAmount':1680,
 'items':[{'dishCode':'DISH-CHICKEN-RICE','quantity':120,'salesAmountTaxIncluded':3360,'discountAmount':0,'timeSlot':'11:00-14:00'}]})
_,b=call('POS analysis','GET','http://127.0.0.1:8080/group/pos/analysis',hq,params={'startDate':today,'endDate':today,'storeId':1})
_,b=call('catalog items','GET','http://127.0.0.1:8080/group/catalog/items',buyer,params={'page':1,'pageSize':50})
items=b['data']['records'] if isinstance(b.get('data'),dict) else b['data']
print('ITEMS',[(i.get('id'),i.get('code'),i.get('name'),i.get('transferPrice'),i.get('minOrderQty'),i.get('orderMultiple')) for i in items])
json.dump(LOG,open('e2e-log.json','w'),ensure_ascii=False,indent=1)

# 理论耗料
_,b=call('consumption analysis','POST','http://127.0.0.1:8080/group/recipes/analysis/consumption',hq,json={'storeId':1,'startDate':today,'endDate':today})
# 订货单：必订品目全带上
req_items=[{'itemId':1,'quantity':25},{'itemId':3,'quantity':10},{'itemId':6,'quantity':20}]
# 补齐其他必订
for i in items:
    if i.get('required')==1 and i['id'] not in (1,3,6):
        q=i.get('minOrderQty') or 1
        req_items.append({'itemId':i['id'],'quantity':q})
tomorrow=(datetime.date.today()+datetime.timedelta(days=2)).isoformat()
_,b=call('requisition create','POST','http://127.0.0.1:8080/group/requisitions',buyer,json={'storeId':1,'expectedDeliveryDate':tomorrow,'remark':'联调测试','items':req_items})
rid=b['data']['id']; print('REQ',rid,b['data'].get('requisitionNumber'),b['data'].get('status'),b['data'].get('totalAmount'))
_,b=call('requisition submit','POST',f'http://127.0.0.1:8080/group/requisitions/{rid}/submit',buyer,headers={'Idempotency-Key':'it-req-001'})
print('SUBMIT',b['data'].get('status'),b['data'].get('approvalLevel'),b['data'].get('currentApprovalLevel'))
for user,tk in [('manager',mgr),('region',login_order('region_east')),('hq_purchaser',login_order('hq_purchaser')),('hq',hq)]:
    _,b=call(f'requisition approve {user}','POST',f'http://127.0.0.1:8080/group/requisitions/{rid}/approve',tk,json={})
    print('APPROVE',user,b.get('code'),(b.get('data') or {}).get('status'),b.get('msg'))
    if (b.get('data') or {}).get('status')=='APPROVED': break
_,b=call('requisition detail','GET',f'http://127.0.0.1:8080/group/requisitions/{rid}',hq)
print('FINAL',b['data'].get('status'),b['data'].get('totalAmount'))
json.dump({'requisitionId':rid,'log':LOG},open('e2e-state.json','w'),ensure_ascii=False,indent=1)
