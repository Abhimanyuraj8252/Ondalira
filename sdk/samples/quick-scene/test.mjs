import assert from 'node:assert/strict';
import {onAction} from './main.mjs';

// Real Ondalira host format: sync onAction(ctx, action), plain ctx snapshot,
// return plain string or JSON.stringify({type, text, commands}).
const ctx = {positionMs: 42500, durationMs: 120000, title: 'Demo', profile: 'default', storage: {}};
const saved = JSON.parse(onAction(ctx, {id: 'save-scene', slot: 'player.chapters', title: 'Save scene'}));
assert.equal(saved.type, 'bookmark');
assert.equal(saved.text, 'Scene 42s');
assert.equal(onAction(ctx, {id: 'other', slot: 'player.chapters', title: 'Other'}), 'Ignored');
assert.equal(JSON.parse(onAction({positionMs: -5}, {id: 'save-scene'})).text, 'Scene 0s');
console.log('Quick Scene host-format checks passed');
