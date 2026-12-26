"""Package verified mod JARs and a source-only archive. Run after the desktop test matrix."""
from pathlib import Path
from versions import artifact,bands
import hashlib, json, shutil, subprocess, sys, zipfile
root=Path(__file__).resolve().parent
out=Path(sys.argv[1]).resolve() if len(sys.argv)>1 else root/'build'/'release'
out.mkdir(exist_ok=True,parents=True)
report=subprocess.check_output([sys.executable,str(root/'tests/report.py')],cwd=root)
subprocess.run([sys.executable,str(root/'tests/dex.py')],cwd=root,check=True)
(out/'verification.json').write_bytes(report)
save_checks=[]
for v in sorted(set(r['version'] for r in json.loads(report))):
    record=json.loads((root/'build'/('check-save-'+v)/'report.json').read_text('utf8'))
    assert record['version']==v and record['sha256']==hashlib.sha256((root/'build'/artifact(v)).read_bytes()).hexdigest()
    assert len(record['cases'])==18 and record['cases']['legacy-tools']=='OK'
    assert record['cases']['missing-content']=='MISSING_MOD' and record['cases']['truncated-with-mod']=='CORRUPT'
    if save_checks:assert save_checks[0]['cases']==record['cases']
    save_checks.append(record)
(out/'save-checks.json').write_text(json.dumps(save_checks,indent=2),'utf8')
docs=['README.md','README.en.md','BUILD.md','TESTS.md','LICENSE','desktops.json']
for name in docs+[artifact(v) for v,_ in bands]:
    shutil.copyfile(root/name if name in docs else root/'build'/name,out/name)
for case,lang in [('coop','zh'),('english','en')]:
    shutil.copyfile(root/'build'/('test-160.8-'+case)/'rooms.png',out/('host-'+lang+'.png'))
for case,lang in [('native-vanilla','zh'),('native-english','en')]:
    shutil.copyfile(root/'build'/('test-160.8-'+case)/'native.png',out/('current-'+lang+'.png'))
include=[root/n for n in docs+['.gitattributes','.gitignore','build.py','versions.py','package.py']]
for folder in ['src','client','shared','locale','tests']:
    include.extend(p for p in (root/folder).rglob('*') if p.is_file() and p.suffix in {'.py','.java','.properties','.tsv','.hjson'})
source=out/'MMCPS-Host-0.1.1-dev2-source.zip'
with zipfile.ZipFile(source,'w',compression=zipfile.ZIP_DEFLATED) as z:
    for path in sorted(include):z.write(path,'MMCPS-Host/'+path.relative_to(root).as_posix())
    for name in ['host-zh.png','host-en.png','current-zh.png','current-en.png']:
        z.write(out/name,'MMCPS-Host/'+name)
with zipfile.ZipFile(source) as z:
    assert z.testzip() is None and not any(x.endswith(('.jar','.msav','.class','.bin','.dex','.log')) for x in z.namelist())
checks=[p for p in sorted(out.iterdir()) if p.is_file() and p.name!='SHA256SUMS.txt']
(out/'SHA256SUMS.txt').write_text(''.join(hashlib.sha256(p.read_bytes()).hexdigest()+'  '+p.name+'\n' for p in checks),encoding='utf8')
print(out)
