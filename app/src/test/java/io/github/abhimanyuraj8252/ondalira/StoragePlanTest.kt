// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira

import io.github.abhimanyuraj8252.ondalira.domain.download.MIB
import io.github.abhimanyuraj8252.ondalira.domain.download.planStorage
import org.junit.Test

class StoragePlanTest {
  @Test fun diskAndBudgetAreSeparateLimits() {
    val disk = planStorage(0, 1024 * MIB, 4096 * MIB, 2048 * MIB)
    check(disk.diskExceeded && !disk.budgetExceeded && disk.shortfall == 1024 * MIB)
    val budget = planStorage(768 * MIB, 2048 * MIB, 1024 * MIB, 512 * MIB)
    check(!budget.diskExceeded && budget.budgetExceeded && budget.shortfall == 256 * MIB)
    val exact = planStorage(20, 80, 100, 80)
    check(!exact.diskExceeded && !exact.budgetExceeded && exact.shortfall == 0L)
  }

  @Test fun noNegativeSpaceOrOverflow() {
    val over = planStorage(Long.MAX_VALUE, 10, 1, Long.MAX_VALUE)
    check(over.available == 0L && over.shortfall == Long.MAX_VALUE)
    check(runCatching { planStorage(-1, 1, 1, 1) }.isFailure)
  }
}
