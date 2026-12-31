export function onAction(ctx, action) {
  // Real Ondalira host format (BundleActions/TimeScript): the entry must be
  // exactly this sync function. ctx is a plain snapshot object
  // {positionMs, durationMs, title, profile, storage, ...} and action is
  // {id, slot, title}. There is no async host API: no ctx.player.snapshot(),
  // no ctx.markers.create(). Return either a short plain string, or
  // JSON.stringify({type, text, commands, ...}); type "bookmark" writes a
  // bookmark and requires the markers.write permission declared in
  // manifest.json. Mediated host commands go in the commands array.
  if (action.id !== "save-scene") return "Ignored";
  const positionMs = Math.max(0, Math.floor(ctx.positionMs || 0));
  return JSON.stringify({
    type: "bookmark",
    text: "Scene " + Math.floor(positionMs / 1000) + "s"
  });
}
