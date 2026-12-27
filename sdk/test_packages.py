from pathlib import Path
from tempfile import TemporaryDirectory
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED
from runpy import run_path
from hashlib import sha256
import subprocess, sys
root = Path(__file__).resolve().parent
read = run_path(str(root/'vqp'))['read']
src = root/'samples/quick-scene'
with TemporaryDirectory() as d:
    path = Path(d)/'sample'
    for args in [['init',str(path),'--template','js'],['validate',str(path)],['test',str(path)],['pack',str(path)]]:
        subprocess.run([sys.executable,str(root/'vqp'),*args],check=True)
    archive = next(path.glob('*.vqp'))
    assert sha256(archive.read_bytes()).hexdigest() == '6898ae0dfef020da4c49df2642a32d65447f8c8b09cee7bc7df6a315327e59bf'
    m, files = read(archive)
    for case in ['../main.mjs','/main.mjs','MAIN.MJS','bad.dex','symlink','compressed','large','api','denied']:
        with ZipFile(archive,'w') as z:
            manifest = files['manifest.json']
            if case == 'api': manifest = manifest.replace(b'"min": 1', b'"min": 5')
            if case == 'denied': manifest = manifest.replace(b'markers.write', b'network.request')
            z.writestr('manifest.json',manifest)
            name = 'main.mjs' if case in ('symlink','compressed','large','api','denied') else case
            info = ZipInfo(name)
            if case == 'symlink': info.external_attr = 0o120777 << 16
            if case == 'compressed': info.compress_type = ZIP_DEFLATED
            z.writestr(info,b'a'*1048577 if case=='large' else files['main.mjs'])
        try: read(archive)
        except ValueError: pass
        else: raise AssertionError(case)
print('PASS 9 package rejection checks')
