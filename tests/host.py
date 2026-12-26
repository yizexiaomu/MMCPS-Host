from pathlib import Path
import os,sys,threading,re,queue,shutil,subprocess as sp,tempfile,time,hashlib,socket
from ports import available_port
base=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(base))
from versions import artifact
java=os.environ.get('CAMPAIGN_JAVA','java')
class Process:
 def __init__(self,dir,log,*args,tag='S',profile=None):
  self.tag=tag;self.log=log;self.q=queue.Queue();self.lines=[]
  self.p=sp.Popen([java,'-XX:ActiveProcessorCount=2','-Xms32m','-Xmx520m','-Dfile.encoding=UTF-8','-Duser.language=en',*map(str,args)],cwd=dir,env=({**os.environ, 'MINDUSTRY_DATA_DIR':str(profile),'APPDATA':str(profile)} if profile else os.environ),creationflags=getattr(sp,"CREATE_NO_WINDOW",0),stdin=sp.PIPE,stdout=sp.PIPE,stderr=sp.STDOUT,encoding='utf8',errors='replace')
  def read():
   for line in self.p.stdout:
    line=re.sub(r'\x1b\[[\d;]*m','',line.rstrip())
    print(self.tag,line,file=log,flush=True)
    self.q.put(line);self.lines.append(line)
  self.t=threading.Thread(target=read,daemon=True);self.t.start()
 def send(self,line):
  print(self.tag,'>',line,file=self.log,flush=True)
  self.p.stdin.write(line+'\n');self.p.stdin.flush()
 def expect(self,part,wait=25):
  end=time.monotonic()+wait
  while time.monotonic()<end:
   try:
    line=self.q.get(timeout=.25)
    if part in line:return line
    if 'CHECK FAILED' in line or 'Exception in thread' in line or re.search(r'(NoSuch|IllegalAccess|AbstractMethod|IncompatibleClassChange|NoClassDefFound|Verify)Error|战役加载失败|未能启动监听',line):raise AssertionError(line)
   except queue.Empty:
    if self.p.poll()!=None:break
  raise AssertionError(self.tag+' missing '+part+' '+str(self.p.poll())+' '+str(self.lines[-2:]))
 def cmd(self,s,expect):
  self.send(s);return self.expect(expect)
 def close(self):
  try:
   if self.p.poll()==None:
    self.send('exit' if self.tag=='S' else 'quit')
    self.p.wait(30)
  finally:
   if self.p.poll()==None:self.p.kill();self.p.wait()
   self.t.join(timeout=2)


def run(v,mode):
 jar=next(f for f in (base/'desktops'/(v+'.jar'),base.parent/'Mindustry-Coop-Campaign/desktops'/(v+'.jar')) if f.is_file())
 out=base/'build'/('test-'+v+'-'+mode);out.mkdir(parents=True,exist_ok=True)
 mod=base/'build'/artifact(v)
 sp.run(['javac','-J-Duser.language=en','-encoding','UTF-8','-cp',str(jar),'-d',str(out),str(base/'tests/CheckClient.java')],check=True)
 port=available_port()
 with tempfile.TemporaryDirectory(dir=out,prefix='profiles-',ignore_cleanup_errors=True) as tmp,(out/'session.log').open('w',encoding='utf8') as log:
  print(v,mode,hashlib.sha256(mod.read_bytes()).hexdigest(),file=log)
  clients=[]
  def peer(tag,bare=False):
   profile=Path(tmp)/tag;md=profile/'mods';md.mkdir(parents=True,exist_ok=True)
   if bare:(md/mod.name).rename(Path(tmp)/'disabled.jar')
   elif tag=='Host' or mode=='peer':shutil.copy2(mod,md)
   if mode in ('mods','native-mods'):shutil.copy2(os.environ['CONTENT_MOD'],md)
   p=Process(profile,log,'-Xmx2600m',('-Duser.language=en' if mode.endswith('english') else '-Duser.language=zh'),('-Duser.country=US' if mode.endswith('english') else '-Duser.country=CN'),'-Dtest.host='+str(tag=='Host').lower(),'-Dmindustry.data.dir='+str(profile),'-Dtest.fps=40','-cp',os.pathsep.join((str(out),str(jar))),'CheckClient',port,tag,tag=tag,profile=profile)
   clients.append(p);ready=p.expect('CHECK READY',90);time.sleep(1)
   if bare:assert 'CHECK READY 0' in ready
   return p
  def act(p,cmd,delay=.6):p.send(cmd);time.sleep(delay)
  def stats(p,*parts,war=False,timeout=15):
   end=time.monotonic()+timeout
   while True:
    line=p.cmd('warstats' if war else 'stats','CHECK WARSTATS ' if war else 'CHECK STATS ')
    if all(x in line for x in parts):print(p.tag,line,flush=True);return line
    if time.monotonic()>end:raise AssertionError((p.tag,parts,line))
    time.sleep(.5)
  def shot(p,key):
   p.cmd('shot '+key,'CHECK SCREEN '+key)
   shutil.copy2(Path(tmp)/p.tag/(key+'.png'),out)
  def launch(key):
   act(a,'dismiss',.3);act(a,'rooms');act(a,'fields',.2)
   print(a.cmd('menu','CHECK MENU '),flush=True)
   if key=='serpulo':shot(a,'rooms')
   act(a,'act mmcps-'+key,.4)
   print(a.expect('MMCPS Host | ',55),flush=True)
   time.sleep(2)
  try:
   a=peer('Host')
   if mode.startswith('native'):
    profile=Path(tmp)/'Host'
    current=profile/'mmcps-host/current'
    def native(p,*parts,timeout=14):
     end=time.monotonic()+timeout
     while True:
      line=p.cmd('native-status','CHECK NATIVE ')
      if all(x in line for x in parts):print(p.tag,line,flush=True);return line
      if time.monotonic()>end:raise AssertionError((parts,line))
      time.sleep(.45)
    def hostform():
     act(a,'dismiss');act(a,'pause-ui');print(a.cmd('menu','CHECK MENU '),flush=True)
     act(a,'host-dialog');print(a.cmd('menu','CHECK MENU '),flush=True)
     assert 'checked=true visible=true' in a.cmd('host-fields','CHECK HOSTFORM ')
    act(a,'dismiss');act(a,'single',16 if mode in ('native','native-english','native-vanilla') else 3)
    native(a,'menu=false','client=false','linked=false')
    act(a,'dismiss');a.cmd('seed-campaign','CHECK SEEDED')
    walls=re.search(r'walls=([1-9]\d*) ',native(a,'paid=2','wave=3','copper=87'))[0]
    hostform()
    shot(a,'native')
    if mode=='native-english':
     assert 'Host this campaign with MMCPS' in a.cmd('menu','CHECK MENU ')
    if mode=='native-cancel':
     act(a,'native-host',.35);act(a,'act mmcps-cancel',1)
     native(a,'menu=false','server=false','client=false','wave=3','linked=false','copper=87',walls)
     for _ in range(80):
      if not list(current.glob('run-*')):break
      time.sleep(.2)
     assert not list(current.glob('run-*'))
     hostform()
    if mode=='native-vanilla':
     act(a,'act mmcps-current');act(a,'native-host',1)
     native(a,'server=true','client=false','wave=3','linked=false','copper=87')
     print('PASS',v,mode,flush=True);return
    if mode=='native-conflict':
     with socket.socket() as sock:
      sock.bind(('',int(port)));sock.listen();act(a,'native-host',1);a.expect('Port unavailable',8)
     native(a,'server=false','client=false','wave=3','linked=false','copper=87')
     hostform()
    act(a,'native-host',1)
    a.expect('MMCPS Host | owner connected',40)
    stats(a,'admin=true','alive=true','wave=3','inventory=87')
    b=peer('Guest')
    stats(b,'admin=false','players=2','wave=3','inventory=87')
    native(b,'linked=true',walls)
    act(b,'/research conveyor',1)
    a.expect('Research Guest | conveyor | used 3',7)
    stats(a,'inventory=84')
    act(a,'/multi on',.95);stats(a,'active=1')
    act(a,'/multi open erekir',4)
    act(a,'/multi join erekir',1)
    stats(a,'erekir 10','players=1','admin=true',timeout=24);stats(b,'serpulo ','players=1','inventory=84')
    if mode=='native-build':
     xy=b.cmd('build-belt','CHECK PLACEMENT ').split('CHECK PLACEMENT ')[1]
     for _ in range(30):
      time.sleep(.4)
      if 'CHECK TILE conveyor' in b.cmd('tile-at '+xy,'CHECK TILE '):break
     else:raise AssertionError('guest could not build')
     stats(b,'inventory=83')
    if mode=='native-external':
     original=next((profile/'saves').glob('sector-serpulo-*.msav'))
     changed=original.read_bytes()+b'EXTERNAL-EDIT'
     original.write_bytes(changed)
     act(a,'leave',1);a.expect('Save changed:',40)
     assert original.read_bytes()==changed and list(current.glob('run-*/campaign/serpulo-*.msav'))
     assert not (current/'pending').exists()
     print('PASS',v,mode,flush=True);return
    if mode=='native-stop':
     act(a,'pause-ui');act(a,'act mmcps-manage');act(a,'act mmcps-stop');act(a,'button 确定')
    elif mode=='native-shutdown':a.close()
    else:act(a,'leave',1)
    a.expect('campaign synchronized',40)
    assert not (current/'pending').exists()
    run,=current.glob('run-*')
    assert (run/'before/campaign.bin').is_file() and list(run.glob('before/serpulo-*.msav'))
    if mode=='native-recovery':
     a.close()
     # Restore the same journal state as an exit just before the final marker deletion.
     (run/'complete').unlink()
     (current/'pending').write_text(run.name,encoding='utf8')
     a=peer('Host')
     assert any('rolled back interrupted campaign write' in line for line in a.lines)
     assert not (current/'pending').exists()
     native(a,'menu=true','belt=false','unlocked=false','stored=87','erekir=false','paid=2')
     act(a,'dismiss');act(a,'single',2)
     native(a,'linked=false','wave=3','copper=87',walls)
     print('PASS',v,mode,flush=True);return
    if mode in ('native-restart','native-shutdown','native-build'):
     a.close();a=peer('Host',bare=True)
    copper='83' if mode=='native-build' else '84'
    native(a,'menu=true','client=false','belt=true','unlocked=true','stored='+copper,'erekir=true')
    act(a,'dismiss');act(a,'single',2)
    native(a,'menu=false','client=false','linked=false','wave=3','copper='+copper,'belt=true','erekir=true',walls)
    if mode=='native-build':assert 'CHECK TILE conveyor' in a.cmd('tile-at '+xy,'CHECK TILE ')
    act(a,'single-reset')
    act(a,'dismiss');act(a,'single-other',2)
    native(a,'menu=false','client=false','linked=false','sector=10')
    if mode=='native-repeat':
     hostform();act(a,'native-host',1);a.expect('MMCPS Host | owner connected',40)
     stats(a,'admin=true','alive=true','erekir 10')
     act(a,'leave',1);a.expect('campaign synchronized',40)
     native(a,'menu=true','stored=84','unlocked=true','erekir=true')
     assert len(list(current.glob('run-*/complete')))==2
    assert not (Path(tmp)/'Host/mmcps-host/room-1').exists()
    print('PASS',v,mode,flush=True);return
   if mode=='conflict':
    with socket.socket() as sock:
     sock.bind(('',int(port)));sock.listen()
     act(a,'dismiss');act(a,'rooms');act(a,'fields');act(a,'act mmcps-serpulo')
     a.expect('Port unavailable',8)
    assert not (Path(tmp)/'Host/mmcps-host/room-1/campaign').exists()
   war=mode in ('duel','siege')
   launch(mode if war else 'serpulo')
   initial=stats(a,'admin=true','alive=true',war=war)
   if not war:home=re.search(r'serpulo \d+',initial)[0]
   b=peer('Guest')
   stats(b,'players=2','admin=false','alive=true',war=war)
   stats(a,'players=2','admin=true','alive=true',war=war)
   act(a,'pause-ui');act(a,'act mmcps-manage')
   assert ('Save now' if mode.endswith('english') else '立即保存') in a.cmd('menu','CHECK MENU ')
   act(a,'act mmcps-room-save',.8)
   if war:
    row=stats(a,'team=',war=True)
    other=stats(b,'team=',war=True)
    assert re.search(r'team=(\S+)',row)[1]!=re.search(r'team=(\S+)',other)[1]
    act(a,'N',1);assert 'closed' not in a.cmd('atlas','CHECK ATLAS')
    act(a,'close');act(a,'/war save')
   else:
    act(b,'/multi on');stats(a,'active=0')
    if mode=='peer':
     act(b,'N',1)
     assert '仅可查看' in b.cmd('atlas','CHECK ATLAS')
     act(b,'close')
    act(a,'N',1);assert 'closed' not in a.cmd('atlas','CHECK ATLAS')
    act(a,'close')
    if mode.startswith('research'):
     assert 'belt=false' in a.cmd('status','CHECK STATUS ')
     a.cmd('mine-copper','CHECK MINING ')
     for step in range(35):
      time.sleep(.45)
      amount=int(re.search(r'inventory=(\d+)',a.cmd('stats','CHECK STATS '))[1])
      if amount>=7:break
     assert amount>=7,amount
     act(a,'mine-stop')
     act(a,'/techperm view',1);act(b,'/research conveyor',1)
     assert 'belt=false' in a.cmd('status','CHECK STATUS ')
     act(a,'/techperm all',1)
     if mode=='research-ui':
      act(a,'J',1);act(a,'pan conveyor');act(a,'click conveyor')
      assert '确认投入' in a.cmd('menu','CHECK MENU ')
      act(a,'button 确认投入');a.expect('Research Host | conveyor | used 5',8)
      act(a,'dismiss')
     else:
      act(b,'/research conveyor',1);a.expect('Research Guest | conveyor | used 5',8)
     for client in [a,b]:assert 'belt=true' in client.cmd('status','CHECK STATUS ')
     assert 'local=false' in a.cmd('wallet','CHECK WALLET ')
    if mode in ('coop','conflict'):
     act(a,'J',1)
     assert 'tree=true' in a.cmd('status','CHECK STATUS ')
     act(a,'close');act(b,'/tech',1)
     assert ' | ' in b.cmd('menu','CHECK MENU ')
     act(b,'close');act(a,'/speed pause',.9);stats(a,'paused=true');stats(b,'paused=true')
     act(a,'/speed resume',.9);stats(b,'paused=false')
     act(a,'/camprole',.9);assert 'owner' in a.cmd('messages','CHECK MESSAGES ')
    act(a,'/multi on',1);stats(a,'active=1')
    if mode=='process':act(a,'/campprocess mode process',1)
    act(a,'/multi open erekir',4)
    if mode=='process':a.expect('local worker started',18)
    act(a,'/multi join erekir',2)
    stats(a,'erekir 10','players=1','admin=true','alive=true',timeout=30)
    stats(b,home,'players=1','alive=true')
    if mode!='peer':
     act(a,'/multi off home',2)
     stats(a,home,'players=2','admin=true','alive=true')
     stats(b,home,'players=2','admin=false','alive=true')
   if mode=='conflict':
    act(a,'pause-ui');act(a,'act mmcps-manage');act(a,'act mmcps-stop');act(a,'button 确定')
   else:act(a,'leave',1)
   a.expect('MMCPS Host | stopped',35)
   time.sleep(1)
   print(b.cmd('state','CHECK STATE '),flush=True)
   assert 'true false' in b.cmd('state','CHECK STATE ')
   print(a.cmd('threads','CHECK THREADS '),flush=True)
   launch('resume' if war else 'continue')
   stats(a,'alive=true','admin=true',war=war)
   act(b,'dismiss');act(b,'join',1);stats(b,'players=2','admin=false','alive=true',war=war)
   if mode.startswith('research'):
    for client in [a,b]:assert 'belt=true' in client.cmd('status','CHECK STATUS ')
   act(a,'leave');a.expect('MMCPS Host | stopped',35)
   assert list((Path(tmp)/'Host/mmcps-host/room-1').rglob('*.msav'))
   time.sleep(1);print(a.cmd('threads','CHECK THREADS '),flush=True)
   assert not any('RejectedExecutionException' in ln or 'Error writing settings' in ln or 'temporary file retained' in ln or 'Room save failed' in ln for ln in a.lines)
   assert not list((Path(tmp)/'Host/saves').rglob('*.msav'))
   assert not list((Path(tmp)/'Guest/mmcps-host').rglob('*.msav'))
   print('PASS',v,mode,flush=True)
  finally:
   for p in reversed(clients):p.close()
if __name__=='__main__':
 run(sys.argv[1],sys.argv[2] if len(sys.argv)>2 else 'coop')
