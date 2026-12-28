// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.domain.download

internal const val MIB = 1024L * 1024L

internal data class StoragePlan(
  val available: Long,
  val shortfall: Long,
  val budgetExceeded: Boolean,
  val diskExceeded: Boolean,
)

/** Budget includes tracked completed files. Free space already excludes those files. */
internal fun planStorage(used: Long, free: Long, budget: Long, request: Long): StoragePlan {
  require(used >= 0 && free >= 0 && budget > 0 && request >= 0)
  val headroom = (budget - used).coerceAtLeast(0L)
  val available = minOf(headroom, free)
  return StoragePlan(
    available = available,
    shortfall = (request - available).coerceAtLeast(0L),
    budgetExceeded = used > budget || request > headroom,
    diskExceeded = request > free,
  )
}
