"""Package verified mod JARs and a source-only archive. Run after the desktop test matrix."""
from pathlib import Path
from versions import artifact,bands
import hashlib, shutil, subprocess, sys, zipfile
root=Path(__file__).resolve().parent
out=Path(sys.argv[1]).resolve() if len(sys.argv)>1 else root/'build'/'release'
out.mkdir(exist_ok=True,parents=True)
report=subprocess.check_output([sys.executable,str(root/'tests/report.py')],cwd=root)
subprocess.run([sys.executable,str(root/'tests/dex.py')],cwd=root,check=True)
(out/'verification.json').write_bytes(report)
docs=['README.md','README.en.md','BUILD.md','TESTS.md','LICENSE','desktops.json']
for name in docs+[artifact(v) for v,_ in bands]:
    shutil.copyfile(root/name if name in docs else root/'build'/name,out/name)
for case,lang in [('coop','zh'),('english','en')]:
    shutil.copyfile(root/'build'/('test-160.8-'+case)/'rooms.png',out/('host-'+lang+'.png'))
include=[root/n for n in docs+['host-zh.png','host-en.png','.gitattributes','.gitignore','build.py','versions.py','package.py']]
for folder in ['src','client','shared','locale','tests']:
    include.extend(p for p in (root/folder).rglob('*') if p.is_file() and p.suffix in {'.py','.java','.properties','.tsv','.hjson'})
source=out/'MMCPS-Host-0.1.0-dev-source.zip'
with zipfile.ZipFile(source,'w',compression=zipfile.ZIP_DEFLATED) as z:
    for path in sorted(include):z.write(path,'MMCPS-Host/'+path.relative_to(root).as_posix())
with zipfile.ZipFile(source) as z:
    assert z.testzip() is None and not any(x.endswith(('.jar','.msav','.class','.bin','.dex','.log')) for x in z.namelist())
checks=[p for p in sorted(out.iterdir()) if p.is_file() and p.name!='SHA256SUMS.txt']
(out/'SHA256SUMS.txt').write_text(''.join(hashlib.sha256(p.read_bytes()).hexdigest()+'  '+p.name+'\n' for p in checks),encoding='utf8')
print(out)
