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
def ologin(u): return call('ordering '+u,'POST','http://127.0.0.1:8080/admin/employee/login',json={'username':u,'password':'Demo@12345'})['data']['token']
hq=ologin('hq_admin'); buyer=ologin('sh001_buyer'); logi=ologin('logistics')
rid=2
call('ordering start-picking','POST',f'http://127.0.0.1:8080/group/requisitions/{rid}/start-picking',logi,header='token',json={})
call('ordering ship','POST',f'http://127.0.0.1:8080/group/requisitions/{rid}/ship',logi,header='token',json={})
b=call('ordering detail','GET',f'http://127.0.0.1:8080/group/requisitions/{rid}',hq,header='token')
items=b['data']['items']
lines=[{'detailId':d['id'],'receivedQty':d['quantity']} for d in items]
b=call('ordering receive','POST',f'http://127.0.0.1:8080/group/requisitions/{rid}/receive',buyer,header='token',json={'items':lines})
print('RECEIVED',b['data'].get('status'),b['data'].get('receivedAmount'))
# finance internal receivable event
fin=call('finance login','POST','http://127.0.0.1:8082/api/auth/login',json={'username':'admin','password':'Demo@12345'})['data']['token']
ev={'eventId':'it-req-received-001','eventType':'REQUISITION_RECEIVED','aggregateId':'REQ20261227000002','occurredAt':datetime.datetime.now().isoformat(),
 'payload':{'contractVersion':3,'requisitionId':2,'requisitionNumber':'REQ20261227000002','storeCode':'SH001','costCenter':'CC-SH001','totalAmount':'723.00','amount':'723.00',
 'items':[{'itemCode':d['itemCode'],'name':d['itemName'],'quantity':str(d['quantity']),'unit':d['orderUnit'],'unitPrice':str(d['unitPrice']),'amount':str(d['amount'])} for d in items]}}
call('finance simulate received','POST','http://127.0.0.1:8082/api/integration/simulate',fin,json={'topic':'requisition-events','event':ev})
call('finance internal receivables','GET','http://127.0.0.1:8082/api/internal-receivables',fin,params={'page':1,'pageSize':20})
# POS sales to finance
today=datetime.date.today().isoformat()
sev={'eventId':'it-sales-001','eventType':'STORE_DAILY_SALES_CLOSED','aggregateId':f'storeDailySales:SH001:{today}','occurredAt':datetime.datetime.now().isoformat(),
 'payload':{'contractVersion':1,'storeCode':'SH001','storeName':'上海静安店','costCenter':'CC-SH001','businessDate':today,'closingVersion':1,'source':'SIMULATE',
 'salesAmountTaxIncluded':'3360.00','salesAmountTaxExcluded':'3169.81','taxAmount':'190.19','guestCount':150,'orderCount':110,
 'cashAmount':'672.00','cardAmount':'1008.00','electronicAmount':'1680.00','paymentSplitKnown':True,
 'items':[{'dishCode':'DISH-CHICKEN-RICE','dishName':'鸡胸肉饭','quantity':'120','salesAmountTaxIncluded':'3360.00','salesAmountTaxExcluded':'3169.81','taxAmount':'190.19','taxRate':'0.06','discountAmount':'0.00'}]}}
call('finance simulate sales','POST','http://127.0.0.1:8082/api/integration/simulate',fin,json={'topic':'sales-events','event':sev})
call('finance store pnl','GET','http://127.0.0.1:8082/api/store-pnl',fin,params={'period':today[:7],'storeCode':'SH001'})
