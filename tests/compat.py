"""Run the shipped checker against disposable saves produced by each supported format family."""
import hashlib, io, json, os, shutil, struct, subprocess, sys, tempfile, time, zlib
from pathlib import Path
from host import Process, base, available_port, artifact

def u16(n):return struct.pack('>H',n)
def u32(n):return struct.pack('>I',n)
def string(s):
    b=s.encode('ascii')
    return u16(len(b))+b

def samples(data):
    raw=zlib.decompress(data)
    assert raw[:4]==b'MSAV'
    version=int.from_bytes(raw[4:8],'big')
    f=io.BytesIO(raw[8:])
    parts=[]
    while f.tell()<len(raw)-8:
        n=int.from_bytes(f.read(4),'big')
        chunk=f.read(n)
        assert len(chunk)==n
        parts.append(chunk)
    assert len(parts)==5+(version>=8)+(version>=11)
    c=2 if version>=12 else 1
    m=c+1+(version==11)
    e=m+1
    def encode(updates):
        chunks=[updates.get(i,b) for i,b in enumerate(parts)]
        return zlib.compress(raw[:8]+b''.join(u32(len(b))+b for b in chunks))
    def modlist(value):
        meta=parts[0]
        start=meta.index(string('mods'))+len(string('mods'))
        end=start+2+int.from_bytes(meta[start:start+2],'big')
        return meta[:start]+string(value)+meta[end:]
    def replace_block(name):
        entry=string('copper-wall')
        assert entry in parts[c]
        return parts[c].replace(entry,string(name),1)
    helper=modlist('[retired-ui:1.0,obsolete-logic:2.1]')
    missing=modlist('[retired-ui:1.0,example:1.2,example-factory:2.1]')
    block=replace_block('example-factory-smelter')
    incomplete=encode({0:missing,c:block})
    assert parts[e][:2]==b'\0\0'
    yield 'clean',data,'OK',''
    yield 'legacy-tools',encode({0:helper}),'OK','retired-ui'
    yield 'mapped-block',encode({0:helper,c:replace_block('mass-conveyor')}),'OK','retired-ui'
    yield 'missing-content',incomplete,'MISSING_MOD','example-factory-smelter'
    yield 'changed-registry',encode({c:block}),'CONTENT','example-factory-smelter'
    yield 'custom-entity',encode({0:missing,e:u16(1)+u16(211)+string('example-factory-robot')+parts[e][2:]}),'MISSING_MOD','entity/example-factory-robot'
    yield 'custom-chunk',encode({0:missing,len(parts)-1:u32(1)+string('example-factory-ledger')+u32(2)+b'ab'}),'MISSING_MOD','chunk/example-factory-ledger'
    yield 'missing-file',None,'MISSING_FILE',''
    yield 'wrong-sector',data,'WRONG_SECTOR',''
    yield 'missing-info',data,'INFO','缺失'
    yield 'bad-info',data,'INFO','无法解析'
    yield 'unsupported',zlib.compress(raw[:4]+u32(900)+raw[8:]),'VERSION','900'
    yield 'bad-magic',zlib.compress(b'BAD!'+raw[4:]),'CORRUPT',''
    yield 'truncated',data[:-8],'CORRUPT',''
    yield 'truncated-with-mod',incomplete[:-10],'CORRUPT',''
    yield 'broken-tile-region',encode({m:parts[m][:-3]}),'CORRUPT',''
    yield 'bad-checksum',data[:-1]+bytes([data[-1]^1]),'CORRUPT',''
    yield 'bad-chunk-length',encode({len(parts)-1:u32(1)+string('test')+u32(4096)}),'CORRUPT',''

def run(v):
    jar=next(p for p in [base/f'desktops/{v}.jar',base.parent/f'Mindustry-Coop-Campaign/desktops/{v}.jar'] if p.is_file())
    mod=base/'build'/artifact(v)
    out=base/'build'/('check-save-'+v)
    out.mkdir(parents=True,exist_ok=True)
    cases={}
    with tempfile.TemporaryDirectory(dir=out,ignore_cleanup_errors=True) as root:
        profile=Path(root)
        (profile/'mods').mkdir()
        shutil.copy2(mod,profile/'mods')
        subprocess.run(['javac','-J-Duser.language=en','-encoding','UTF-8','-cp',str(jar),'-d',root,str(base/'tests/CheckClient.java')],check=True)
        log=io.StringIO()
        p=Process(profile,log,'-Xmx1800m','-Dtest.host=true','-Dmindustry.data.dir='+root,'-Dtest.fps=40',
                  '-cp',os.pathsep.join((root,str(jar))),'CheckClient',available_port(),'Test',tag='Host',profile=profile)
        try:
            p.expect('CHECK READY',70)
            p.send('dismiss');time.sleep(.5);p.send('single');time.sleep(3)
            original=profile/'saves'/p.cmd('check-source','CHECK SOURCE ').split('CHECK SOURCE ')[1]
            data=original.read_bytes()
            probe=profile/'probe.msav'
            for name,sample,kind,detail in samples(data):
                if sample is None:probe.unlink(missing_ok=True)
                else:probe.write_bytes(sample)
                report=p.cmd('check-save '+name,'CHECK REPORT ')
                assert 'CHECK REPORT '+name+' '+kind+' ' in report and detail in report,report
                if kind=='MISSING_MOD':
                    assert '缺少模组 example-factory ' in report and 'Missing mod example-factory ' in report,report
                    assert '损坏' not in report and 'retired-ui' not in report,report
                if kind=='CORRUPT':assert '存档损坏' in report and 'Missing mod' not in report,report
                if sample is not None:assert probe.read_bytes()==sample
                cases[name]=kind
            print('PASS',v,len(cases),'save checks')
        except Exception:
            print('\n'.join(p.lines[-14:]));raise
        finally:p.close()
    (out/'report.json').write_text(json.dumps(dict(version=v,sha256=hashlib.sha256(mod.read_bytes()).hexdigest(),cases=cases),indent=2),'utf8')

if __name__=='__main__':
    for v in sys.argv[1:] or ['140','147','157.4','160.5','160.8']:run(v)
