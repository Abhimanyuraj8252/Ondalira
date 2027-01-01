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
    subprocess.run([sys.executable,str(root/'vqp'),'init',str(path),'--template','js'],check=True)
    # The shipped sample test.mjs still models the old async fake-host API,
    # which the Android host does not execute. Exercise `vqp test` plumbing
    # in this temp copy with a test in the real sync host format instead.
    (path/'test.mjs').write_text(
        "import assert from 'node:assert/strict';\n"
        "import {onAction} from './main.mjs';\n"
        "const ctx = {positionMs:42500,durationMs:90000,title:'Clip',profile:'default',storage:{}};\n"
        "const action = {id:'save-scene',slot:'player.more',title:'Save current scene'};\n"
        "assert.deepEqual(JSON.parse(onAction(ctx,action)),{type:'bookmark',text:'Scene 42s'});\n"
        "assert.equal(typeof onAction(ctx,{...action,id:'other'}),'string');\n",
        encoding='utf-8')
    for args in [['validate',str(path)],['test',str(path)],['pack',str(path)]]:
        subprocess.run([sys.executable,str(root/'vqp'),*args],check=True)
    archive = next(path.glob('*.vqp'))
    assert sha256(archive.read_bytes()).hexdigest() == '4afb0ee823027ab0c5269bf11f9fa001e8a0f6748cc2d88400443e8e30c3b6ba'
    m, files = read(archive)
    for case in ['../main.mjs','/main.mjs','MAIN.MJS','bad.dex','symlink','compressed','api','denied']:
        with ZipFile(archive,'w') as z:
            manifest = files['manifest.json']
            if case == 'api': manifest = manifest.replace(b'"min": 1', b'"min": 5')
            if case == 'denied': manifest = manifest.replace(b'markers.write', b'network.request')
            z.writestr('manifest.json',manifest)
            name = 'main.mjs' if case in ('symlink','compressed','api','denied') else case
            info = ZipInfo(name)
            if case == 'symlink': info.external_attr = 0o120777 << 16
            if case == 'compressed': info.compress_type = ZIP_DEFLATED
            z.writestr(info,files['main.mjs'])
        try: read(archive)
        except ValueError: pass
        else: raise AssertionError(case)
    # No fixed size cap: an entry past the old 1 MiB limit is accepted.
    with ZipFile(archive,'w') as z:
        z.writestr('manifest.json',files['manifest.json'])
        z.writestr('main.mjs',files['main.mjs']+b'//'+b'a'*1048577)
    read(archive)
print('PASS 8 package rejection checks')
print('PASS large package accepted without fixed size cap')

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

# Sample-vs-host-format validation: the quick-scene sample must match the
# exact sync entry contract BundleActions.decodeFromSource accepts
# (`export function onAction(ctx, action) {` ... `}`), with a plain-object
# ctx and a string / JSON.stringify(...) return. No async fake-host API.
import json
sample = root/'samples/quick-scene'
entry = (sample/'main.mjs').read_text(encoding='utf-8').strip()
assert entry.startswith('export function onAction(ctx, action) {'), 'entry must start with the exact host prefix'
assert entry.endswith('}'), 'entry must end with the function closing brace'
code = '\n'.join(line for line in entry.splitlines() if not line.strip().startswith('//'))
for banned in ('async ', 'await ', 'ctx.player.snapshot', 'ctx.markers'):
    assert banned not in code, f'fake-host API in sample entry: {banned}'
manifest = json.loads((sample/'manifest.json').read_text(encoding='utf-8'))
assert manifest['runtime'] == 'js-module' and manifest['entry'] == 'main.mjs'
assert {'player.read', 'ui.action', 'markers.write'} <= set(manifest['permissions'])
action_ids = [a['id'] for a in manifest['actions']]
assert 'save-scene' in action_ids, 'manifest must declare the action the entry handles'
host_sim = (
    "import assert from 'node:assert/strict';\n"
    f"import {{onAction}} from {json.dumps((sample/'main.mjs').as_uri())};\n"
    "const ctx = {positionMs:42500,durationMs:90000,title:'Clip',profile:'default',storage:{},"
    "player:null,queue:null,library:null,subtitles:null,downloads:null,settings:null,pickedFile:null};\n"
    "const action = {id:'save-scene',slot:'player.more',title:'Save current scene'};\n"
    "const raw = onAction(ctx,action);\n"
    "assert.equal(typeof raw,'string','host parses a string return, not a raw object');\n"
    "assert.deepEqual(JSON.parse(raw),{type:'bookmark',text:'Scene 42s'});\n"
    "assert.equal(typeof onAction(ctx,{...action,id:'other'}),'string');\n"
    "console.log('host-format simulation ok');\n"
)
out = subprocess.check_output(['node','--input-type=module','-e',host_sim], text=True)
assert 'host-format simulation ok' in out
print('PASS quick-scene sample matches sync onAction(ctx, action) host format')

# typescript-panel: manifest must declare actions so BundleActions.supported()
# can be true, and must honestly state the shipped source does not execute.
ts = json.loads((root/'samples/typescript-panel/manifest.json').read_text(encoding='utf-8'))
assert ts['runtime'] == 'js-module' and ts['actions'], 'typescript-panel manifest needs declared actions'
assert all(a['id'] and a['slot'] in ('player.more', 'player.chapters', 'player.panel')
           and 0 < len(a['title']) <= 40 for a in ts['actions'])
assert {'player.read', 'ui.action'} <= set(ts['permissions'])
assert 'network.request' not in ts['permissions'] and not ts.get('allowedDomains')
assert 'does not execute' in ts.get('description', ''), 'manifest must not overclaim execution'
print('PASS typescript-panel manifest declares actions and states source-only status')

# General V2 bundles: CLI validate/pack mirrors the Android host rules
# (slots, network allowedDomains, event actions, import-only runtimes).
with TemporaryDirectory() as folder:
    proj = Path(folder)/'plug'
    cli = [sys.executable, str(root/'vqp')]
    subprocess.run(cli+['init', str(proj), '--template','bundle'], check=True)
    subprocess.run(cli+['validate', str(proj), '--template','bundle'], check=True)
    subprocess.run(cli+['pack', str(proj), '--template','bundle'], check=True)
    archive = proj/'dev.example.my-plugin.vqp'
    m2, files2, executable = sdk['read_bundle'](archive)
    assert executable and m2['allowedDomains'] == ['api.example.com']
    assert set(files2) == {'manifest.json','index.mjs'}
    out = subprocess.check_output(cli+['inspect', str(archive)], text=True)
    assert 'network.request' in out
    # Network without usable domains, bad slot, unknown permission: rejected.
    base = json.loads((proj/'manifest.json').read_text(encoding='utf-8'))
    for change in [dict(allowedDomains=[]), dict(allowedDomains=['*']),
                   dict(actions=[{'id':'x','slot':'player.top','title':'X'}]),
                   dict(permissions=base['permissions']+['root.access']),
                   dict(actions=[])]:
        bad = dict(base); bad.update(change)
        try:
            sdk['validate_bundle_manifest'](bad)
        except ValueError:
            continue
        raise AssertionError(change)
    # Event-subscription bundle (onEvent entry) validates as executable.
    ev = dict(base, permissions=['player.read','ui.action','events.subscribe'],
              allowedDomains=[],
              actions=[{'id':'playback_started','slot':'player.more','title':'On start'}])
    assert sdk['validate_bundle_manifest'](ev) is True
    # Import-only runtimes validate as non-executable, never as runnable.
    lua = dict(base, runtime='lua-restricted', entry='x.lua', actions=[],
               permissions=['player.read'], allowedDomains=[])
    assert sdk['validate_bundle_manifest'](lua) is False
print('PASS general V2 bundle validate/pack mirrors host rules')

# Extension-point catalog: docs/PLUGIN_SYSTEM.md lists every registry ID;
# README only links to it (no giant table in README).
import re
registry = (root.parent/'app/src/main/java/io/github/abhimanyuraj8252/ondalira/ui/preferences/ExtensionPoints.kt').read_text(encoding='utf-8')
ids = re.findall(r'ExtensionPoint\(\s*"([^"]+)",', registry)
assert len(ids) >= 40 and len(ids) == len(set(ids)), ids
docs_page = (root.parent/'docs/PLUGIN_SYSTEM.md').read_text(encoding='utf-8')
missing = [i for i in ids if f'`{i}`' not in docs_page]
assert not missing, f'docs/PLUGIN_SYSTEM.md missing IDs: {missing}'
readme = (root.parent/'README.md').read_text(encoding='utf-8')
assert 'docs/PLUGIN_SYSTEM.md' in readme
assert '| `home.top` |' not in readme, 'full ID table must not live in README'
print(f'PASS extension-point catalog docs cover all {len(ids)} registry IDs')
