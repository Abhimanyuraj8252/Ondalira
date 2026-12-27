import assert from 'node:assert/strict';
import {onAction} from './main.mjs';

const good = {sessionId:'a',positionMs:42500,seekable:true};
const action = {id:'save-scene', invocationId:'once'};
const rows = new Map();
let profile='default', session='a', granted=true, media=good;
const ctx = {
  player: {snapshot:async()=>media && Object.freeze({...media})},
  markers: {create:async data=>{
    if (!granted || profile !== 'default') throw Error('denied');
    if (data.sessionId !== session) throw Error('stale');
    if (!rows.has(data.requestId)) rows.set(data.requestId,{...data,id:rows.size+1});
    return rows.get(data.requestId);
  }}
};
for (media of [null,{...good,seekable:false},{...good,positionMs:NaN},{...good,positionMs:-1}])
  assert.equal((await onAction(ctx,action)).status,'unavailable');
media=good;
granted=false;
await assert.rejects(onAction(ctx,action),/denied/);
granted=true;
for(let i=0;i<2;i++) assert.deepEqual(await onAction(ctx,action),{status:'saved',markerId:1});
assert.equal(rows.size,1);
assert.equal(rows.get('once').positionMs,42500);
assert.equal(rows.get('once').label,'Scene 42s');
session='b';
await assert.rejects(onAction(ctx,action),/stale/);
session='a'; profile='guest';
await assert.rejects(onAction(ctx,action),/denied/);
console.log('Quick Scene fake-host checks passed');
