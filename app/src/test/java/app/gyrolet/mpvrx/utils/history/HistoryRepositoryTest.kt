// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.utils.history

import app.gyrolet.mpvrx.database.dao.HistoryIdentity
import app.gyrolet.mpvrx.database.dao.RecentlyPlayedDao
import app.gyrolet.mpvrx.database.entities.RecentlyPlayedEntity
import app.gyrolet.mpvrx.database.repository.RecentlyPlayedRepositoryImpl
import java.lang.reflect.Proxy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Test

class HistoryRepositoryTest {
  @Test fun clearsAllPagesBeforeShowingHistory() = runBlocking {
    val rows = (1..503).map { id ->
      val folder = if (id % 2 == 0) ".private" else "public"
      RecentlyPlayedEntity(id, "/Videos/$folder/$id.mp4", "$id.mp4", timestamp = id.toLong())
    }.toMutableList()
    val type = RecentlyPlayedDao::class.java
    val dao = Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, args ->
      when (method.name) {
        "historyIdentities" -> rows.filter { it.id > args[0] as Int }.take(200).map { HistoryIdentity(it.id, it.filePath, it.fileName) }
        "removeHistoryIds" -> { rows.removeAll { it.id in (args[0] as List<*>) }; Unit }
        "deleteByFilePath" -> { rows.removeAll { it.filePath == args[0] }; Unit }
        "observeRecentlyPlayed" -> flow { emit(rows.toList()) }
        "getRecentlyPlayedCount" -> rows.size
        else -> error("Unexpected history mutation: " + method.name)
      }
    } as RecentlyPlayedDao
    val repository = RecentlyPlayedRepositoryImpl(dao)
    val visible = repository.observeRecentlyPlayed(1000).first()
    check(visible.size == 252 && visible.all { it.id % 2 == 1 })
    repository.addRecentlyPlayed("/Videos/.private/2.mp4", "2.mp4")
    repository.addRecentlyPlayed("/Videos/public/.movie.mp4", ".movie.mp4")
    check(repository.getRecentlyPlayedCount() == 252)
  }
}
