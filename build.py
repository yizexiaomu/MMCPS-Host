from pathlib import Path
import json,hashlib, zipfile, subprocess as sp, tempfile, sys,os
root=Path(__file__).resolve().parent
os.chdir(root)
dep=root.parent/'Mindustry-Coop-Campaign'
jar=Path(os.environ.get('GAME_JAR',next((x for x in (root/'desktops/160.8.jar',dep/'desktops/160.8.jar') if x.exists()),root/'desktops/160.8.jar'))).resolve()
assert hashlib.sha256(jar.read_bytes()).hexdigest()==json.loads((root/'desktops.json').read_text())['160.8']['sha256']
out=Path('build');out.mkdir(exist_ok=True)
from versions import bands,artifact
def write(name,items):
 with zipfile.ZipFile(out/name,'w') as z:
  for k,v in items.items():
   info=zipfile.ZipInfo(k,(2026,1,1,0,0,0));info.compress_type=zipfile.ZIP_DEFLATED;z.writestr(info,v)
 print(name,hashlib.sha256((out/name).read_bytes()).hexdigest())
with tempfile.TemporaryDirectory(dir=out) as tmp:
  # Embed the same UTF-8 message table in Java and Android bytecode.
  table=Path(tmp)/'Dictionary.java'
  rows=Path('locale/en.tsv').read_text('utf8').splitlines()
  pairs=[r.split('\t',1) for r in rows if r]
  assert all(len(p)==2 and p[0] for p in pairs) and len(dict(pairs))==len(pairs)
  table.write_text('package coopclock; final class Dictionary{static final String[] entries={'+','.join(json.dumps(x,ensure_ascii=False) for p in pairs for x in p)+'};}', 'utf8')
  sp.run(['javac','-J-Duser.language=en','-encoding','utf8','--release','8','-proc:none','-cp',str(jar),'-d',tmp,str(table)]+[str(p) for d in ('src','client','shared') for p in sorted(Path(d).rglob('*.java'))],check=True)
  files={p.relative_to(tmp).as_posix():p.read_bytes() for p in sorted(Path(tmp).rglob('*.class'))}
  assert all(k.startswith(('cooptech/','coopclock/','coopcampaign/','mmcpshost/')) for k in files)
  r8=Path(os.environ.get('R8_JAR',root/'r8.jar' if (root/'r8.jar').exists() else dep/'r8.jar')).resolve()
  assert hashlib.sha256(r8.read_bytes()).hexdigest()=='4733945987ee0a840fafc34080b135259e01678412e07212b23f706334290294'
  guest=[str(Path(tmp)/k) for k in files if k.startswith(('cooptech/','coopclock/')) or k=='mmcpshost/HostMod.class']
  sp.run(['java','-cp',str(r8),'com.android.tools.r8.D8','--release','--min-api','21','--lib',os.environ['JAVA_HOME'],'--classpath',str(jar),'--output',tmp]+guest,check=True)
  assert not (Path(tmp)/'classes2.dex').exists()
  files['classes.dex']=(Path(tmp)/'classes.dex').read_bytes()
  files['META-INF/LICENSE']=Path('LICENSE').read_bytes()

  files['coopcampaign/bundle_zh_CN.properties']=Path('locale/zh_CN.properties').read_bytes()
  files['coopcampaign/bundle.properties']=b''
  for floor,end in bands:
   files['mod.hjson']=Path('client/mod.hjson').read_text('utf-8-sig').replace('minGameVersion: 140',f'minGameVersion: {floor}').encode('utf8')
   write(artifact(floor),files)
