package com.dannx.walls.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.dannx.walls.R
import com.dannx.walls.data.FeedCache
import com.dannx.walls.data.WidgetConfigPrefs
import com.dannx.walls.data.WidgetSettings
import com.dannx.walls.data.WidgetSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * System widget-configuration screen: pick the source for one widget
 * instance, then trigger its first update. Launched by the launcher when
 * the widget is added (see daily_widget_info.xml).
 */
@OptIn(ExperimentalMaterial3Api::class)
class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(Activity.RESULT_CANCELED)
        val widgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        val store = WidgetConfigPrefs(this)
        val initial = store.widgetSettings(widgetId)
        setContent {
            MaterialTheme {
                var selected by remember { mutableStateOf(initial.source) }
                var collectionId by remember { mutableStateOf(initial.collectionId) }
                Scaffold(
                    topBar = { TopAppBar(title = { Text(stringResource(R.string.widget_configure_title)) }) },
                ) { padding ->
                    Column(
                        Modifier.fillMaxSize().padding(padding).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SourceRow(
                            selected = selected == WidgetSource.DAILY,
                            label = stringResource(R.string.widget_source_daily),
                            onClick = { selected = WidgetSource.DAILY },
                        )
                        SourceRow(
                            selected = selected == WidgetSource.RANDOM,
                            label = stringResource(R.string.widget_source_random),
                            onClick = { selected = WidgetSource.RANDOM },
                        )
                        SourceRow(
                            selected = selected == WidgetSource.COLLECTION,
                            label = stringResource(R.string.widget_source_collection),
                            onClick = { selected = WidgetSource.COLLECTION },
                        )
                        if (selected == WidgetSource.COLLECTION) {
                            CollectionPicker(
                                selectedId = collectionId,
                                onSelect = { collectionId = it },
                            )
                        }
                        Button(
                            onClick = {
                                store.saveWidgetSettings(
                                    widgetId,
                                    WidgetSettings(selected, collectionId),
                                )
                                val update = Intent(
                                    this@WidgetConfigActivity,
                                    DailyWallpaperWidget::class.java,
                                ).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                                    .putExtra(
                                        AppWidgetManager.EXTRA_APPWIDGET_IDS,
                                        intArrayOf(widgetId),
                                    )
                                sendBroadcast(update)
                                setResult(
                                    Activity.RESULT_OK,
                                    Intent().putExtra(
                                        AppWidgetManager.EXTRA_APPWIDGET_ID,
                                        widgetId,
                                    ),
                                )
                                finish()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.widget_configure_save))
                        }
                        TextButton(onClick = { finish() }) {
                            Text(stringResource(R.string.action_cancel))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceRow(selected: Boolean, label: String, onClick: () -> Unit) {
    androidx.compose.foundation.layout.Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun CollectionPicker(selectedId: String, onSelect: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var collections by remember { mutableStateOf(emptyList<com.dannx.walls.data.WallpaperCollection>()) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        collections = withContext(Dispatchers.IO) {
            runCatching { FeedCache(context).readCollections() }.getOrDefault(emptyList())
        }
    }
    Text(stringResource(R.string.widget_pick_collection))
    LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items(collections, key = { it.id }) { collection ->
            SourceRow(
                selected = selectedId == collection.id,
                label = collection.name,
                onClick = { onSelect(collection.id) },
            )
        }
    }
}
