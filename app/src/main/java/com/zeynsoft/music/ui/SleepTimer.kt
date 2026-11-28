package com.zeynsoft.music.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.zeynsoft.music.R
import com.zeynsoft.music.player.PlayerConnection

@Composable
fun SleepTimerDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sleep_timer)) },
        text = {
            Column {
                listOf(5, 15, 30, 45, 60).forEach { m ->
                    Text(stringResource(R.string.minutes, m), modifier = Modifier.fillMaxWidth().clickable {
                        PlayerConnection.sleepIn(m * 60_000L)
                        Toast.makeText(ctx, ctx.getString(R.string.sleep_timer_set, m), Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }.padding(vertical = 12.dp))
                }
                Text(stringResource(R.string.sleep_end_of_track), modifier = Modifier.fillMaxWidth().clickable { PlayerConnection.sleepAtEndOfTrack(); onDismiss() }.padding(vertical = 12.dp))
                HorizontalDivider()
                Text(stringResource(R.string.sleep_timer_off), modifier = Modifier.fillMaxWidth().clickable { PlayerConnection.cancelSleep(); onDismiss() }.padding(vertical = 12.dp))
                HorizontalDivider()
                Text(stringResource(R.string.speed), modifier = Modifier.padding(top = 12.dp))
                androidx.compose.foundation.layout.Row {
                    listOf(0.75f, 1f, 1.25f, 1.5f).forEach { s -> TextButton(onClick = { PlayerConnection.setSpeed(s) }) { Text("${s}x") } }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        containerColor = Palette.SurfaceHigh,
    )
}
