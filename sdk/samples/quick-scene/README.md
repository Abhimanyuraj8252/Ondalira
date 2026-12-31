# Quick Scene sample

Uses `player.read`, `ui.action` and `markers.write`. The entry is the real
Ondalira host format: a sync `export function onAction(ctx, action)` where
`ctx` is a plain snapshot object and the return value is a plain string or
`JSON.stringify({type, text, commands})`. There is no async host API.

Run `vqp test` with Node 22+ on trusted source, then `vqp pack`.
