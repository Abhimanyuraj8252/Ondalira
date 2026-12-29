export interface MediaSnapshot {
  sessionId: string;
  title?: string;
  positionMs: number;
  durationMs?: number;
  seekable: boolean;
}

export interface ActionInvocation {
  id: string;
  invocationId: string;
}

export interface OndaliraHostContext {
  player: {
    snapshot(): Promise<MediaSnapshot | null>;
  };
  markers: {
    create(input: {
      sessionId: string;
      positionMs: number;
      label: string;
      requestId: string;
    }): Promise<{ id: string }>;
  };
}
