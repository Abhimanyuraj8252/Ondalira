// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.domain.thumbnail

/** Bound concurrent frame allocation even on budget devices with many cores. */
internal fun thumbnailParallelism(lowMemory: Boolean, cores: Int = Runtime.getRuntime().availableProcessors()): Int =
  cores.coerceIn(1, if (lowMemory) 2 else 8)
