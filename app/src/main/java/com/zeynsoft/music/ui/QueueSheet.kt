package com.zeynsoft.music.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zeynsoft.music.R
import com.zeynsoft.music.player.PlayerConnection
import com.zeynsoft.music.player.AutoQueue

/** Queue: now playing + up next; tap = jump, ✕ = remove; autoplay switch. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(onDismiss: () -> Unit) {
    val st by PlayerConnection.state.collectAsState()
    var auto by remember { mutableStateOf(AutoQueue.enabled) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Palette.Surface) {
        LazyColumn {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.autoplay), color = Palette.Text, modifier = Modifier.weight(1f))
                    Switch(auto, { auto = it; AutoQueue.enabled = it }, colors = SwitchDefaults.colors(checkedTrackColor = Palette.Accent))
                }
            }
            st.song?.let { cur ->
                item { SectionTitle(stringResource(R.string.now_playing)) }
                item { SongRow(cur, onClick = {}) }
            }
            item { SectionTitle(stringResource(R.string.next_up)) }
            itemsIndexed(st.queue) { i, s ->
                if (i > st.index) Row(verticalAlignment = Alignment.CenterVertically) {
                    SongRow(s, onClick = { PlayerConnection.skipTo(i) }, modifier = Modifier.weight(1f))
                    IconButton(onClick = { PlayerConnection.remove(i) }) { Icon(Icons.Filled.Close, stringResource(R.string.delete), tint = Palette.TextDim) }
                }
            }
            item { Text("", fontSize = 40.sp) }
        }
    }
}
