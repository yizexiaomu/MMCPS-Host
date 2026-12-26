"""Check the actual desktop integration logs against the current artifacts. No player IDs exported."""
from pathlib import Path
import hashlib, json, re, sys, zipfile
base=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(base))
from versions import artifact
matrix={
 '140':'coop native native-vanilla',
 '147':'siege native',
 '157.4':'coop duel research-ui mods native native-mods native-restart native-build',
 '160.5':'siege mods native-mods',
 '160.8':('coop duel research peer conflict process english native native-repeat native-conflict '
          'native-external native-recovery native-stop native-shutdown native-vanilla native-english native-cancel native-build')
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
  if mode.startswith('native'):
   assert 'CHECK FAILED' not in log and 'CHECK HOSTFORM 2 checked=true visible=true' in log,(version,mode)
   assert not re.search(r'RejectedExecutionException|Error writing settings|NoSuchMethodError|Room save failed|temporary file retained',log)
   assert re.search(r'Host CHECK NATIVE .*linked=false walls=[1-9]\d* paid=2 wave=3 copper=87',log)
   if mode=='native-vanilla':
    assert 'Host > act mmcps-current' in log and re.search(r'client=false server=true .*linked=false .*wave=3 copper=87',log)
    assert 'MMCPS Host | owner connected' not in log
    rows.append(dict(version=version,mode=mode,jar=name,sha256=digest,room_starts=0,clean_stops=0,vanilla_host=True))
    continue
   n=2 if mode=='native-repeat' else 1
   assert log.count('MMCPS Host | owner connected')==n and log.count('MMCPS Host | stopped')>=n
   assert re.search(r'Host CHECK STATS .*alive=true admin=true wave=3 .*inventory=87',log)
   assert re.search(r'Guest CHECK NATIVE .*client=true .*linked=true walls=[1-9]\d* .*wave=3 copper=87',log)
   assert 'Research Guest | conveyor | used 3 | completed true' in log
   assert 'Host CHECK STATS erekir 10 ' in log and re.search(r'Guest CHECK STATS serpulo \d+ .*players=1 alive=true .*inventory=84',log)
   if mode=='native-external':
    assert 'Save changed:' in log and 'campaign synchronized' not in log
   else:
    assert log.count('campaign synchronized')==n and 'campaign synchronized · 2 maps' in log
    if mode=='native-recovery':
     assert 'rolled back interrupted campaign write' in log
     assert re.search(r'Host CHECK NATIVE menu=false .*belt=false unlocked=false stored=87 erekir=false linked=false walls=[1-9]\d* paid=2 wave=3 copper=87',log)
    else:
     copper='83' if mode=='native-build' else '84'
     assert re.search(rf'Host CHECK NATIVE menu=false .*belt=true unlocked=true stored={copper} erekir=true linked=false walls=[1-9]\d* paid=5 wave=3 copper={copper}',log)
     assert re.search(r'Host CHECK NATIVE menu=false client=false server=false sector=10 .*linked=false',log)
   if mode in ('native-restart','native-shutdown','native-build'):assert 'Host CHECK READY 0' in log.split('campaign synchronized')[-1]
   if mode=='native-build':
    coords=re.search(r'Guest CHECK PLACEMENT (\d+ \d+)',log)[1]
    assert 'Guest CHECK TILE conveyor' in log and 'Host > tile-at '+coords in log and 'Host CHECK TILE conveyor' in log
   if mode=='native-stop':assert 'Host > act mmcps-stop' in log
   if mode=='native-english':assert 'Host this campaign with MMCPS' in log
   if mode=='native-conflict':assert 'Port unavailable' in log
   if mode=='native-cancel':assert 'Host > act mmcps-cancel' in log
   if mode=='native-mods':assert log.count('Loading mod: 饱和火力')>=2
   rows.append(dict(version=version,mode=mode,jar=name,sha256=digest,room_starts=n,clean_stops=n,
                    writebacks=log.count('campaign synchronized'),rollback=mode=='native-recovery',conflict_protected=mode=='native-external'))
   continue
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
