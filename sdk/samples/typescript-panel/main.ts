import type { ActionInvocation, OndaliraHostContext } from "./ondalira-sdk";

export async function onAction(ctx: OndaliraHostContext, action: ActionInvocation) {
  if (action.id !== "metadata-bookmark") return { status: "ignored" };
  const snap = await ctx.player.snapshot();
  if (!snap || !snap.sessionId || !Number.isFinite(snap.positionMs)) {
    return { status: "unavailable" };
  }
  const secs = Math.floor(snap.positionMs / 1000);
  const label = `${snap.title ?? "Clip"} @ ${secs}s`;
  const marker = await ctx.markers.create({
    sessionId: snap.sessionId,
    positionMs: Math.floor(snap.positionMs),
    label,
    requestId: action.invocationId,
  });
  return { status: "saved", markerId: marker.id };
}
