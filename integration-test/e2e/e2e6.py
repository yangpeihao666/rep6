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
    print(name,r.status_code,json.dumps(b,ensure_ascii=False)[:900],flush=True)
    return b
fin=call('finance login','POST','http://127.0.0.1:8082/api/auth/login',json={'username':'admin','password':'Demo@12345'})['data']['token']
today=datetime.date.today().isoformat()
ev={'eventId':'it-purchase-001','eventType':'PURCHASE_RECEIVED','aggregateId':'purchaseOrder:PO20261227101957174','occurredAt':datetime.datetime.now().isoformat(),
 'payload':{'contractVersion':1,'receiptNo':'GR20261227101958915','poNo':'PO20261227101957174','supplierId':1,'supplierCode':'SUP-FRESH','supplierName':'鲜达食品供应','warehouseCode':'WH-CENTRAL','totalAmount':'900.00','amount':'900.00','taxRate':'0','taxAmount':'0.00','items':[{'materialCode':'M-CHICKEN','materialName':'鸡胸肉','quantity':'50','unit':'kg','unitPrice':'18.00','amount':'900.00'}]}}
call('finance simulate purchase','POST','http://127.0.0.1:8082/api/integration/simulate',fin,json={'topic':'inventory-events','event':ev})
call('finance payables','GET','http://127.0.0.1:8082/api/payables',fin,params={'page':1,'pageSize':20})
call('finance vouchers','GET','http://127.0.0.1:8082/api/vouchers',fin,params={'page':1,'pageSize':20})
call('finance create supplier','POST','http://127.0.0.1:8082/api/suppliers',fin,json={'code':'SUP-FRESH','name':'鲜达食品供应','invoiceRegistrationNo':'T1234567890123','paymentTermsDays':30})
due=(datetime.date.today()+datetime.timedelta(days=30)).isoformat()
b=call('finance invoice create','POST','http://127.0.0.1:8082/api/invoices',fin,json={'supplierCode':'SUP-FRESH','invoiceNo':'INV-IT-001','invoiceDate':today,'dueDate':due,'poNo':'PO20261227101957174','receiptNo':'GR20261227101958915','amount':990,'taxAmount':90,'taxRate':0.10})
inv=b['data']; iid=inv.get('id') if isinstance(inv,dict) else inv
call('finance invoice match','POST',f'http://127.0.0.1:8082/api/invoices/{iid}/match',fin,json={})
call('finance payables after match','GET','http://127.0.0.1:8082/api/payables',fin,params={'page':1,'pageSize':20})
b=call('finance bank accounts','GET','http://127.0.0.1:8082/api/bank-accounts',fin,params={'page':1,'pageSize':10})
print('BANK',b)
