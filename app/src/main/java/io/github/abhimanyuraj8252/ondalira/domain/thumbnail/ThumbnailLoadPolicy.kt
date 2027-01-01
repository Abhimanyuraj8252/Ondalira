// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.domain.thumbnail

/**
 * Bound concurrent frame extraction even on many-core budget devices. Each generation can hold a
 * native decoder (FFmpeg/MediaCodec) plus full-size frame buffers, so core count is not a safe
 * limit: eight parallel x265 extractions starve each other, fail seeks and jank scrolling.
 * Three keeps visible cards filling quickly while leaving CPU for the UI and playback.
 */
internal fun thumbnailParallelism(lowMemory: Boolean, cores: Int = Runtime.getRuntime().availableProcessors()): Int =
  cores.coerceIn(1, if (lowMemory) 2 else 3)

/** Cached JPEG decoding is cheaper than extraction but still allocates; bound it separately. */
internal fun thumbnailCachedReadParallelism(
  lowMemory: Boolean,
  cores: Int = Runtime.getRuntime().availableProcessors(),
): Int = cores.coerceIn(1, if (lowMemory) 2 else 4)
