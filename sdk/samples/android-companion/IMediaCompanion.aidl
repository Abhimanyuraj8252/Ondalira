package dev.ondalira.companion;

interface IMediaCompanion {
    int getApiVersion();
    String describeCapability();
    boolean onPlaybackBookmark(String sessionId, long positionMs, String title);
}
