package com.hazem.itqan.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.hazem.itqan.R
import com.hazem.itqan.data.Store
import com.hazem.itqan.drive.BackupSummary
import com.hazem.itqan.drive.Backups
import com.hazem.itqan.drive.DriveBackup
import com.hazem.itqan.drive.DriveFile
import com.hazem.itqan.ui.theme.Palette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

/** "Today 3:40 AM", "18 December 9:10 PM". */
@Composable
private fun momentText(ms: Long): String {
    val at = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    val today = LocalDate.now()
    val day = when (at.toLocalDate()) {
        today -> stringResource(R.string.day_today)
        today.minusDays(1) -> stringResource(R.string.day_yesterday)
        else -> dayText(at.toLocalDate().toEpochDay())
    }
    val time = at.format(DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(LocalContext.current)) "HH:mm" else "h:mm a", LocalConfiguration.current.locales[0]))
    return day + " " + localDigits(time, isArabic())
}

@Composable
private fun summaryText(s: BackupSummary): String = listOfNotNull(
    if (s.memorized > 0) pluralStringResource(R.plurals.sum_memorized, s.memorized, num(s.memorized)) else null,
    if (s.khatma > 0) pluralStringResource(R.plurals.sum_khatma, s.khatma, num(s.khatma)) else null,
    if (s.tasks > 0) pluralStringResource(R.plurals.sum_tasks, s.tasks, num(s.tasks)) else null,
).ifEmpty { listOf(stringResource(R.string.sum_empty)) }.joinToString(" · ")

/** Everything about keeping the reader's data: their own Google Drive where the phone has Google's services, and a file. */
@Composable
fun BackupScreen(store: Store, onBack: () -> Unit) {
    val context = LocalContext.current
    val available = remember { DriveBackup.available(context) }
    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        PageBar(stringResource(R.string.backup_page), onBack = onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (available) DrivePart(store)
            BackupCard(store)
            UndoRow()
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** The way back from the last restore, while what was on the phone before it is still kept. */
@Composable
private fun UndoRow() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val data by Store.get(context).data.collectAsStateWithLifecycle()
    var turn by remember { mutableStateOf(0) }
    val at = remember(turn, data) { Backups.undoable(context) } ?: return
    var ask by remember { mutableStateOf(false) }
    LinkCard(ItqanIcons.History, stringResource(R.string.undo_restore), stringResource(R.string.undo_restore_sub, momentText(at))) { ask = true }
    if (ask) Confirm(R.string.undo_restore, stringResource(R.string.undo_restore_ask), R.string.undo_restore_yes, { ask = false }) {
        ask = false
        scope.launch { runCatching { Backups.undo(context) }; turn++ }
    }
}

@Composable
private fun Confirm(title: Int, text: String, yes: Int, onDismiss: () -> Unit, onYes: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Palette.Card, title = { Text(stringResource(title)) }, text = { Text(text) },
        confirmButton = { TextButton(onClick = onYes) { Text(stringResource(yes), color = Palette.GreenText) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = Palette.Muted) } },
    )
}

@Composable
private fun DrivePart(store: Store) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by DriveBackup.state(context).collectAsStateWithLifecycle()
    val s = state ?: return
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<Int?>(null) }
    // Google's own code when it would not do the sign-in, shown with the words so a report of it can be traced.
    var code by remember { mutableStateOf<Int?>(null) }
    var files by remember { mutableStateOf<List<DriveFile>?>(null) }
    // The backup offered in place of what is on the phone; [first] while the account is just being connected.
    var offer by remember { mutableStateOf<DriveFile?>(null) }
    var first by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    /** One thing at a time, and any failure said in words. */
    fun job(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        note = null
        code = null
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: DriveBackup.NotAllowed) {
                note = R.string.drive_not_allowed
            } catch (e: DriveBackup.NeedsSignIn) {
                note = R.string.drive_stopped_sub
            } catch (e: Exception) {
                android.util.Log.w("ItqanDrive", e.message ?: e.javaClass.simpleName)
                code = DriveBackup.refusal(e)
                note = if (code == null) R.string.drive_failed else R.string.drive_refused
            } finally {
                busy = false
            }
        }
    }

    suspend fun signedIn(r: AuthorizationResult) {
        val token = r.accessToken
        if (token == null) {
            note = R.string.drive_not_allowed
            return
        }
        if (r.grantedScopes.none { it.endsWith("drive.appdata") }) {
            note = R.string.drive_not_allowed
            return
        }
        val there = DriveBackup.connected(context, token)
        files = there
        // Another phone's backup (or this one's before a reinstall), with something in it: the reader says which to go on with.
        val mine = DriveBackup.device(context)
        val other = there.firstOrNull { it.device != mine && !it.summary.empty }
        if (other != null && there.none { it.device == mine }) {
            first = true
            offer = other
        } else {
            DriveBackup.backUp(context, force = false)
            files = DriveBackup.list(context)
        }
    }

    val google = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        job { signedIn(DriveBackup.answer(context.activity() ?: throw DriveBackup.NotAllowed(), result.data)) }
    }
    fun connect() = job {
        val r = DriveBackup.authorize(context, email = if (s.needsSignIn) s.email else "")
        val pi = r.pendingIntent
        if (r.hasResolution() && pi != null) google.launch(IntentSenderRequest.Builder(pi.intentSender).build()) else signedIn(r)
    }
    LaunchedEffect(s.connected) {
        if (s.connected && files == null && !s.needsSignIn && !busy) job { files = DriveBackup.list(context) }
    }

    ItqanCard(padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).background(Palette.GreenTint, CircleShape), contentAlignment = Alignment.Center) {
                Icon(ItqanIcons.Cloud, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Google Drive", style = MaterialTheme.typography.titleMedium)
                Text(if (s.connected) s.email else stringResource(R.string.drive_sub), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
            if (s.connected && !s.needsSignIn) Chip(stringResource(R.string.drive_connected), Palette.GreenText, Palette.GreenTint)
        }
        if (s.connected) {
            HorizontalDivider(Modifier.padding(vertical = 12.dp), color = Palette.Line)
            Text(stringResource(R.string.drive_last), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            Text(if (s.lastSaved == 0L) stringResource(R.string.drive_none_yet) else momentText(s.lastSaved), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.drive_daily), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }
        Spacer(Modifier.height(12.dp))
        when {
            !s.connected -> MainButton(stringResource(R.string.drive_connect), Modifier.fillMaxWidth(), enabled = !busy) { connect() }
            s.needsSignIn -> MainButton(stringResource(R.string.drive_reconnect), Modifier.fillMaxWidth(), enabled = !busy) { connect() }
            else -> MainButton(stringResource(R.string.drive_now), Modifier.fillMaxWidth(), enabled = !busy) {
                job {
                    DriveBackup.backUp(context, force = true)
                    files = DriveBackup.list(context)
                    note = R.string.backup_saved
                }
            }
        }
        if (busy) Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(18.dp), color = Palette.GreenText, strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.drive_busy), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }
        note?.let { InlineNote(if (it == R.string.drive_refused) stringResource(it, code?.toString().orEmpty()) else stringResource(it)) }
    }
    InlineNote(stringResource(R.string.drive_private))

    val list = files.orEmpty()
    if (s.connected && list.isNotEmpty()) ItqanCard(padding = 16.dp) {
        val mine = remember { DriveBackup.device(context) }
        Text(stringResource(R.string.drive_kept), style = MaterialTheme.typography.titleMedium)
        list.take(20).forEachIndexed { i, f ->
            if (i > 0) HorizontalDivider(color = Palette.Line)
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(ItqanIcons.Phone, contentDescription = null, tint = Palette.Muted, modifier = Modifier.size(20.dp))
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text((if (f.device == mine) stringResource(R.string.this_phone) else f.phone.ifBlank { stringResource(R.string.other_phone) }) + " · " + momentText(f.savedAt), style = MaterialTheme.typography.titleSmall)
                    Text(summaryText(f.summary), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                }
                TextButton(onClick = { first = false; offer = f }, enabled = !busy) { Text(stringResource(R.string.backup_replace), color = Palette.GreenText) }
            }
        }
    }
    if (s.connected) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        TextButton(onClick = { DriveBackup.disconnect(context); files = null; note = null }, enabled = !busy) { Text(stringResource(R.string.drive_disconnect), color = Palette.Muted) }
        if (list.isNotEmpty()) TextButton(onClick = { deleting = true }, enabled = !busy) { Text(stringResource(R.string.drive_delete), color = Palette.Muted) }
    }

    offer?.let { f ->
        Choose(
            f, Backups.summary(store.current), first,
            onDrive = {
                offer = null
                job {
                    note = if (DriveBackup.restore(context, f)) R.string.backup_restored else R.string.backup_not_valid
                    if (first) DriveBackup.backUp(context, force = false)
                    files = DriveBackup.list(context)
                }
            },
            onPhone = {
                offer = null
                if (first) job {
                    DriveBackup.backUp(context, force = false)
                    files = DriveBackup.list(context)
                }
            },
        )
    }
    if (deleting) Confirm(R.string.drive_delete, stringResource(R.string.drive_delete_ask), R.string.drive_delete_yes, { deleting = false }) {
        deleting = false
        job {
            DriveBackup.deleteAll(context)
            files = null
        }
    }
}

/** The two side by side, so nothing is replaced blindly. */
@Composable
private fun Choose(f: DriveFile, phone: BackupSummary, first: Boolean, onDrive: () -> Unit, onPhone: () -> Unit) {
    AlertDialog(
        onDismissRequest = { if (!first) onPhone() }, containerColor = Palette.Cream,
        title = { Text(stringResource(if (first) R.string.choose_found else R.string.choose_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Side(stringResource(R.string.choose_drive), momentText(f.savedAt), f.summary, true, onDrive)
                Side(stringResource(R.string.this_phone), stringResource(R.string.slot_now), phone, false, onPhone)
                Text(stringResource(R.string.choose_kept), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
        },
        confirmButton = { TextButton(onClick = onDrive) { Text(stringResource(R.string.choose_use_drive), color = Palette.GreenText) } },
        dismissButton = { TextButton(onClick = onPhone) { Text(stringResource(R.string.choose_keep_phone), color = Palette.GreenText) } },
    )
}

@Composable
private fun Side(title: String, at: String, s: BackupSummary, main: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(if (main) Palette.GreenTint else Palette.Card, RoundedCornerShape(16.dp))
            .border(1.dp, if (main) Palette.GreenText else Palette.Line, RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(14.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(at, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        Text(summaryText(s), style = MaterialTheme.typography.bodyMedium)
    }
}
