# H2 适配：剥离 Oracle 函数唯一索引（CASE），生产 Oracle 保留原脚本。
# 用法：python3 adapt-schema.py <源schema.sql> <目标.sql>
import re,sys,pathlib
src,dst=sys.argv[1],sys.argv[2]
s=pathlib.Path(src).read_text(encoding='utf-8')
# H2 不支持 Oracle 函数唯一索引，测试库去掉（生产 Oracle 保留，唯一性靠应用 CAS 兜底）
def _drop(m):
    return '' if 'CASE' in m.group(0).upper() else m.group(0)
s=re.sub(r'CREATE UNIQUE INDEX .*?;',_drop,s,flags=re.S|re.I)
pathlib.Path(dst).write_text(s,encoding='utf-8')
