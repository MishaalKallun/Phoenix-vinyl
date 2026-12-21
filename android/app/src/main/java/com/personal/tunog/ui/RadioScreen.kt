package com.personal.tunog.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personal.tunog.app

@Composable
fun RadioScreen(player: PlayerUi?) {
    val radio = LocalContext.current.app.radio
    val stations by radio.stations.collectAsStateWithLifecycle()
    val loading by radio.loading.collectAsStateWithLifecycle()
    val error by radio.error.collectAsStateWithLifecycle()
    val favorites by radio.favorites.collectAsStateWithLifecycle()

    var query by rememberSaveable { mutableStateOf("") }
    var favOnly by rememberSaveable { mutableStateOf(false) }

    val shown = remember(stations, query, favOnly, favorites) {
        val q = query.trim().lowercase()
        stations.filter { s ->
            (!favOnly || s.uuid in favorites) &&
                (q.isEmpty() || q in s.name.lowercase() || q in s.tags.lowercase() || q in s.state.lowercase())
        }.sortedByDescending { it.uuid in favorites }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                placeholder = { Text("Search PH stations") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { radio.refresh() }) { Icon(Icons.Rounded.Refresh, "Refresh") }
        }
        Row(Modifier.padding(horizontal = 12.dp)) {
            FilterChip(selected = favOnly, onClick = { favOnly = !favOnly }, label = { Text("Favorites") })
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(12.dp)) }
        if (!loading && stations.isEmpty() && error == null) {
            Text("No stations yet.", modifier = Modifier.padding(16.dp))
        }

        LazyColumn(Modifier.fillMaxSize()) {
            itemsIndexed(shown, key = { _, s -> s.uuid }) { i, s ->
                val playing = player?.item?.mediaId == "radio:${s.uuid}"
                ListItem(
                    headlineContent = {
                        Text(
                            s.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    },
                    supportingContent = { Text(s.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingContent = { Artwork(s.favicon, Modifier.size(44.dp)) },
                    trailingContent = {
                        IconButton(onClick = { radio.toggleFavorite(s.uuid) }) {
                            val fav = s.uuid in favorites
                            Icon(
                                if (fav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                "Favorite",
                                tint = if (fav) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    modifier = Modifier.clickable { player?.playList(shown.map { it.toMediaItem() }, i) },
                )
            }
        }
    }
}
