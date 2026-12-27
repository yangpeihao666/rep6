# 五系统联调验收脚本（2026-12-27 实跑版，脱敏整理）
# 演示口令 Demo@12345 / Mes@123456 仅本地联调种子账号，上线必改；勿用于任何真实环境。
# 状态文件（e2e-state*.json / e2e-log.json）写在当前目录，已 gitignore；重复跑需换事件 ID 或重置测试库。
exec(open('e2e3.py').read().split("today=")[0])
b=call('mes work orders','GET','http://127.0.0.1:8084/api/work-orders',mgr,params={'page':1,'pageSize':50})
recs=b['data'] if isinstance(b['data'],list) else b['data']['records']
print([(x['id'],x['planId'],x['productCode'],x['status'],x['plannedQty']) for x in recs])
wo=[x for x in recs if x['planId']==1002 and x['status']=='PENDING_RELEASE'][0]; wid=wo['id']
call('wo release','POST',f'http://127.0.0.1:8084/api/work-orders/{wid}/release',mgr,json={})
for it in [
 {'itemCode':'SEA-SOY','itemName':'生抽酱油','batchNo':'OPEN-CENTRAL-SOY','supplierCode':'SUP-GRAIN','supplierName':'丰年粮油','standardQty':55,'actualQty':55,'unit':'kg','unitCost':7},
 {'itemCode':'ING-OIL','itemName':'食用油','batchNo':'OPEN-CENTRAL-OIL','supplierCode':'SUP-GRAIN','supplierName':'丰年粮油','standardQty':20,'actualQty':20,'unit':'kg','unitCost':12},
 {'itemCode':'SEA-SALT','itemName':'精制盐','batchNo':'OPEN-CENTRAL-SALT','supplierCode':'SUP-GRAIN','supplierName':'丰年粮油','standardQty':5,'actualQty':5,'unit':'kg','unitCost':4},
 {'itemCode':'ING-VEG','itemName':'时令蔬菜','batchNo':'OPEN-CENTRAL-VEG','supplierCode':'SUP-FRESH','supplierName':'鲜达食品供应','standardQty':28,'actualQty':28,'unit':'kg','unitCost':1.2}]:
    call('feeding '+it['itemCode'],'POST',f'http://127.0.0.1:8084/api/work-orders/{wid}/feeding',op,json=it)
call('start-processing','POST',f'http://127.0.0.1:8084/api/work-orders/{wid}/start-processing',op,json={})
b=call('wo detail','GET',f'http://127.0.0.1:8084/api/work-orders/{wid}',op)
ops=b['data'].get('operations') or []
print('OPS',[(o.get('id'),o.get('stepName') or o.get('name'),o.get('ccp'),o.get('status')) for o in ops])
for o in ops:
    sid=o['id']
    call(f'op{sid} start','POST',f'http://127.0.0.1:8084/api/work-orders/{wid}/operations/{sid}/start',op,json={'operatorName':'操作工张三'})
    call(f'op{sid} complete','POST',f'http://127.0.0.1:8084/api/work-orders/{wid}/operations/{sid}/complete',op,json={'measuredValue':90,'actualHours':0.5})
call('submit-quality','POST',f'http://127.0.0.1:8084/api/work-orders/{wid}/submit-quality',op,json={})
b=call('quality list','GET','http://127.0.0.1:8084/api/quality',qa,params={'page':1,'pageSize':50})
recs=b['data'] if isinstance(b['data'],list) else b['data']['records']
qid=[x for x in recs if x.get('workOrderId')==wid][-1]['id']
call('quality judge','POST',f'http://127.0.0.1:8084/api/quality/{qid}/judge',qa,json={'result':'PASS','items':[{'name':'盐分','standard':'3%','actual':'3.1%','passed':True}]})
b=call('wo complete','POST',f'http://127.0.0.1:8084/api/work-orders/{wid}/complete',mgr,json={'goodQty':95,'defectQty':3,'lossQty':2,'laborHours':10})
print('COMPLETED',b['data'].get('status'),b['data'].get('batchNo'),b['data'].get('actualCost'))
call('trace','GET',f"http://127.0.0.1:8084/api/trace/batch/{b['data'].get('batchNo')}",mgr)
json.dump({'workOrderId':wid,'batchNo':b['data'].get('batchNo')},open('e2e-state3.json','w'))
