// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.utils.history

internal object HiddenPath {
  fun hasDotComponent(path: String): Boolean =
    path.splitToSequence('/', '\\').any { it.startsWith('.') && it != "." && it != ".." }
}
