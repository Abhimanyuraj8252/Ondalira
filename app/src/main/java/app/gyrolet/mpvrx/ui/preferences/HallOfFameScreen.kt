package app.gyrolet.mpvrx.ui.preferences

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.popSafely
import kotlinx.serialization.Serializable

@Serializable
object HallOfFameScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val stack = LocalBackStack.current
    Scaffold(topBar = { SettingsTopAppBar("Hall of Fame", { stack.popSafely() }) }) { padding ->
      androidx.compose.foundation.lazy.LazyColumn(
        modifier = Modifier.settingsScaffoldPadding(padding),
        contentPadding = settingsContentPadding(PaddingValues(16.dp)),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        item {
          Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text("ONDALIRA", style = MaterialTheme.typography.labelLarge)
              Text("Community credits", style = MaterialTheme.typography.headlineSmall)
              if (honorees.isEmpty()) Text("No contributors have been featured yet.")
            }
          }
        }
        items(honorees.size) { index ->
          val (name, contribution) = honorees[index]
          ListItem(headlineContent = { Text(name) }, supportingContent = { Text(contribution) })
        }
      }
    }
  }
}

// Curated locally. Each entry pairs a public display name with a contribution.
private val honorees = listOf<Pair<String, String>>()
