# 五系统联调验收脚本（2026-12-27 实跑版，脱敏整理）
# 演示口令 Demo@12345 / Mes@123456 仅本地联调种子账号，上线必改；勿用于任何真实环境。
# 状态文件（e2e-state*.json / e2e-log.json）写在当前目录，已 gitignore；重复跑需换事件 ID 或重置测试库。
import requests,re,hashlib,base64,os,json
S=requests.Session(); S.trust_env=False
verifier=base64.urlsafe_b64encode(os.urandom(32)).decode().rstrip('=')
challenge=base64.urlsafe_b64encode(hashlib.sha256(verifier.encode()).digest()).decode().rstrip('=')
# portal client redirect uri from realm
# realm 文件在门户仓库；WORKSPACE_ROOT 为五系统同级父目录，缺省按同级布局推导
_ws=os.environ.get('WORKSPACE_ROOT',os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','..','..'))
realm=json.load(open(os.path.join(_ws,'sky-portal','keycloak','sky-group-realm.json')))
portal=[c for c in realm['clients'] if c['clientId']=='portal'][0]
print('redirectUris',portal.get('redirectUris'))
redirect=portal['redirectUris'][0].replace('/*','')
params={'client_id':'portal','response_type':'code','scope':'openid profile','redirect_uri':redirect,'code_challenge':challenge,'code_challenge_method':'S256','state':'it-state'}
r=S.get('http://localhost:8180/auth/realms/sky-group/protocol/openid-connect/auth',params=params,timeout=60)
print('auth page',r.status_code,r.url[:120])
m=re.search(r'action="([^"]+)"',r.text)
print('action',m.group(1)[:160]); print('cookies',S.cookies.get_dict())
action=m.group(1).replace('&amp;','&')
r=S.post(action,data={'username':'admin','password':'Demo@12345','credentialId':''},timeout=60,allow_redirects=False)
print('login post',r.status_code,r.headers.get('Location','')[:200],re.findall(r'kc-feedback-text[^>]*>([^<]+)',r.text))
loc=r.headers.get('Location','')
code=re.search(r'code=([^&]+)',loc).group(1)
r=S.post('http://localhost:8180/auth/realms/sky-group/protocol/openid-connect/token',data={'grant_type':'authorization_code','client_id':'portal','code':code,'redirect_uri':redirect,'code_verifier':verifier},timeout=60)
print('token',r.status_code)
tok=r.json(); print('token keys',list(tok.keys()))
access=tok['access_token']
r=S.get('http://localhost:8180/auth/realms/sky-group/protocol/openid-connect/userinfo',headers={'Authorization':'Bearer '+access},timeout=60)
print('userinfo',r.status_code,re.findall(r'kc-feedback-text[^>]*>([^<]+)',r.text))
# access token 只打印长度，不落盘，避免凭据进仓库
print('access token length',len(access))
