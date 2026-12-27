export async function onAction(ctx, action) {
  if (action.id !== "save-scene") return;
  const media = await ctx.player.snapshot();
  if (!media || !media.sessionId || !Number.isFinite(media.positionMs)
      || media.positionMs < 0 || !media.seekable) {
    return { status: "unavailable" };
  }
  const atMs = Math.floor(media.positionMs);
  const marker = await ctx.markers.create({
    sessionId: media.sessionId,
    positionMs: atMs,
    label: "Scene " + Math.floor(atMs / 1000) + "s",
    requestId: action.invocationId
  });
  return { status: "saved", markerId: marker.id };
}
