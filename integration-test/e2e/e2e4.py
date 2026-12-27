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
    print(name,r.status_code,json.dumps(b,ensure_ascii=False)[:700],flush=True)
    return b
erp=call('erp login','POST','http://127.0.0.1:8081/api/auth/login',json={'username':'admin','password':'Demo@12345'})['data']['token']
today=datetime.date.today().isoformat(); exp=(datetime.date.today()+datetime.timedelta(days=7)).isoformat()
def sim(name,etype,payload,eid):
    ev={'eventId':eid,'eventType':etype,'contractVersion':1,'occurredAt':datetime.datetime.now().isoformat(),'payload':payload}
    return call(name,'POST','http://127.0.0.1:8081/api/integration/simulate-event',erp,json={'eventJson':json.dumps(ev)})
sim('erp production completed','WORK_ORDER_COMPLETED',{'workOrderNo':'WO-20261228-1008','productCode':'SEM-SAUSE','productName':'中央厨房秘制酱料包','batchNo':'B20261228-SEMI-SAUCE-001-01','quantity':'190','unit':'袋','productionDate':today,'expiryDate':exp,'actualUnitCost':'5.66','warehouseCode':'WH-CENTRAL'},'it-prod-001')
for code,batch,qty,unit in [('SEA-SOY','OPEN-CENTRAL-SOY','10','桶'),('ING-OIL','OPEN-CENTRAL-OIL','1','桶'),('SEA-SALT','OPEN-CENTRAL-SALT','10','袋'),('ING-VEG','OPEN-CENTRAL-VEG','5.6','包')]:
    sim('erp material consumed '+code,'MATERIAL_CONSUMED',{'workOrderNo':'WO-20261228-1008','itemCode':code,'materialBatchNo':batch,'quantity':qty,'unit':unit},'it-cons2-'+code)
call('erp batches','GET','http://127.0.0.1:8081/api/inventory/batches',erp,params={'page':1,'pageSize':50})
