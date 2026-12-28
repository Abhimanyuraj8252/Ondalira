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

sdk = run_path(str(root/'vqp'))
for path in (root/'samples/actions').glob('*.json'):
    assert sdk['read_action'](path)['api'] == 1
with TemporaryDirectory() as folder:
    filename = Path(folder)/'note.json'
    cli = [sys.executable, str(root/'vqp')]
    subprocess.run(cli+['init', str(filename), '--template','action','--label','Study'], check=True)
    assert 'Study 9s' in subprocess.check_output(cli+['test',str(filename),'--position-ms','9999'], text=True)
    assert subprocess.run(cli+['init',str(filename)],capture_output=True).returncode
    base = sdk['read_action'](filename)
    for change in [dict(api=True),dict(id='a/b'),dict(operation='run'),dict(label='\u202e'),
                   dict(title='🐲'*21),dict(enabled=True),dict(label='')]:
        try:
            sdk['validate_action'](base | change)
        except ValueError:
            continue
        raise AssertionError(change)
    filename.write_text('{"api":1,"api":1}', encoding='utf-8')
    try:
        sdk['read_action'](filename)
    except ValueError as error:
        assert 'duplicate' in str(error)
    else:
        raise AssertionError('duplicate key accepted')
print('PASS player action creation, preview and validation')

import tempfile
with tempfile.TemporaryDirectory() as folder:
    for sample in (root/'samples/actions').glob('*.json'):
        local = Path(folder)/sample.name
        local.write_bytes(sample.read_bytes())
        bundle = sdk['pack_action'](local)
        assert sdk['inspect_action'](bundle) == sdk['read_action'](sample)
        with ZipFile(bundle,'a') as archive:
            archive.writestr('../unexpected',b'bad')
        try:
            sdk['inspect_action'](bundle)
        except ValueError:
            pass
        else:
            raise AssertionError('unexpected file accepted')
print('PASS action package round trips and extra file rejection')
