// SPDX-License-Identifier: AGPL-3.0-or-later
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
import {runInNewContext} from 'node:vm'

const html=readFileSync(new URL('studio.html',import.meta.url),'utf8')
const fields={}
for(const [,id,attrs] of html.matchAll(/id="([^"]+)"([^>]*)>/g)){
  fields[id]={value:attrs.match(/value="([^"]*)"/)?.[1]??'',replaceChildren(...items){this.items=items}}
}
fields.op.value='bookmark'
runInNewContext(html.split('<script>')[1].split('</script>')[0],{
  document:{getElementById:id=>fields[id]},Option:class {constructor(label,value){Object.assign(this,{label,value})}},TextEncoder,TextDecoder
})
const f=fields
assert.equal(f.undo.disabled,true)
f.snapshot.onclick()
f.elapsed.onclick()
assert.match(f.changes.textContent,/Removes bookmark writing/)
f.undo.onclick()
assert.equal(f.identifier.value,'study-note')
f.redo.onclick()
assert.equal(f.op.value,'timestamp')
f.restore.onclick()
assert.equal(f.op.value,'bookmark')
f.undo.onclick()
f.scene.onclick()
assert.equal(f.redo.disabled,true)
for(let i=0;i<25;i++)f.snapshot.onclick()
assert.equal(f.versions.items.length,20)
f.identifier.value='BAD ID'
f.identifier.oninput()
assert.equal(f.snapshot.disabled,true)
assert.equal(f.save.disabled,true)
f.undo.onclick()
assert.equal(f.identifier.value,'scene-note')
async function load(raw){
 const data=new TextEncoder().encode(raw)
 await f.file.onchange({target:{files:[{size:data.length,arrayBuffer:async()=>data.buffer}]}})
}
const valid=JSON.stringify({api:1,id:'test',title:'Test',operation:'timestamp',label:'At'})
await load(valid)
assert.equal(f.identifier.value,'test')
await load(valid.replace('{','{"id":"hidden",'))
assert.match(f.notice.textContent,/Cannot open/)
f.undo.onclick()
assert.equal(f.identifier.value,'scene-note')
console.log('Studio history, recipes, imports and validation passed')
const clock=readFileSync(new URL('samples/actions/clock.json',import.meta.url),'utf8')
await load(clock)
assert.equal(f.sourcebox.hidden,false)
assert.equal(f.simulate.disabled,true)
assert.deepEqual(JSON.parse(f.code.textContent),JSON.parse(clock))
f.source.value='é'.repeat(1025)
f.source.oninput()
assert.equal(f.save.disabled,false)
f.undo.onclick()
assert.equal(f.save.disabled,false)
console.log('Script imports stay inert and large sources have no fixed size cap')
