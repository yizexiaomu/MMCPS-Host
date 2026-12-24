"""Check the actual desktop integration logs against the current artifacts. No player IDs exported."""
from pathlib import Path
import hashlib, json, re, sys, zipfile
base=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(base))
from versions import artifact
matrix={
 '140':'coop',
 '147':'siege',
 '157.4':'coop duel research-ui mods',
 '160.5':'siege mods',
 '160.8':'coop duel research peer conflict process english'
}
rows=[]
for version,modes in matrix.items():
 for mode in modes.split():
  name=artifact(version)
  path=base/'build'/name
  digest=hashlib.sha256(path.read_bytes()).hexdigest()
  with zipfile.ZipFile(path) as z:
   assert z.testzip() is None
   assert not any(x.startswith(('mindustry/','arc/')) or x=='plugin.hjson' for x in z.namelist())
   assert 'mmcpshost/HostMod.class' in z.namelist() and 'coopcampaign/HostedRoom.class' in z.namelist()
  log=(base/'build'/f'test-{version}-{mode}'/'session.log').read_text('utf8')
  assert log.startswith(f'{version} {mode} {digest}'),(version,mode,'stale build')
  assert log.count('MMCPS Host | stopped')==log.count('CHECK THREADS clear')==2,(version,mode,'teardown')
  assert log.count('MMCPS Host | owner connected')==2 and 'CHECK FAILED' not in log
  assert not re.search(r'RejectedExecutionException|Error writing settings|NoSuchMethodError|Room save failed|temporary file retained',log)
  assert len(re.findall(r'Guest CHECK (?:WAR)?STATS .*players=2 alive=true admin=false',log))>=2
  assert re.search(r'Host CHECK (?:WAR)?STATS .*players=2 alive=true admin=true',log)
  if mode in ('duel','siege'):
   sectors=re.findall(r'PvP ready '+mode+r' first=(\d+)',log)
   assert len(sectors)==2 and sectors[0]==sectors[1]
   assert 'team=sharded' in log and 'team=crux' in log
  else:
   assert 'Host CHECK STATS erekir 10 ' in log
   assert re.search(r'Guest CHECK STATS serpulo \d+ .*players=1 alive=true',log)
  if mode=='process':assert 'local worker started' in log
  if mode=='conflict':assert 'Port unavailable' in log
  if mode=='peer':assert '仅可查看' in log
  if mode=='english':assert 'Save now' in log and 'Resume last match' in log
  if mode.startswith('research'):
   assert 'used 5 | completed true' in log and log.count('belt=true')>=4 and 'WALLET local=false' in log
  if mode=='mods':assert 'Loading mod: 饱和火力' in log
  rows.append(dict(version=version,mode=mode,jar=name,sha256=digest,room_starts=2,clean_stops=2))
print(json.dumps(rows,ensure_ascii=False,indent=2))
