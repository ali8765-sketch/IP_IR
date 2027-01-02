package com.v2ray.ang.ui.chapar

import android.webkit.WebView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.disabled
import com.v2ray.ang.R
import com.v2ray.ang.dto.ExitCountry
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun ChaparScreen(
    state: ChaparUiState,
    versionName: String,
    language: ChaparLanguage,
    onAction: (ChaparAction) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var chooseLanguage by rememberSaveable { mutableStateOf(false) }
    var showLicenses by rememberSaveable { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        Backdrop()
        // The gradient is drawn on a plain Box, which sets no content color; without this, text defaults to black in dark mode.
        CompositionLocalProvider(LocalContentColor provides colors.onBackground) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val account = state.account
            TopBar(onSettings = { showSettings = true }, settingsEnabled = account is AccountState.SignedIn && !state.busy)
            state.update?.let { UpdateCard(it, onAction) }
            if (account == AccountState.SignedOut || account == AccountState.NeedsNickname) {
                state.serverProblem?.let { Notice(stringResource(serverTitle(it)) + "\n" + stringResource(serverHint(it))) }
            }
            when {
                !state.loaded || account == AccountState.Loading -> CenteredProgress()
                account == AccountState.SignedOut -> SignInContent(state.busy, state.accountError, onAction)
                account == AccountState.NeedsNickname -> NicknameContent(state.busy, state.accountError, onAction)
                account is AccountState.SignedIn -> HomeContent(state, account, onAction)
            }
            Spacer(Modifier.height(24.dp))
        }
        }
    }

    if (showSettings) {
        SettingsSheet(
            nickname = (state.account as? AccountState.SignedIn)?.nickname.orEmpty(),
            versionName = versionName,
            language = language,
            accountActionsEnabled = state.accountActionsEnabled,
            onDismiss = { showSettings = false },
            onChooseLanguage = {
                showSettings = false
                chooseLanguage = true
            },
            onShowLicenses = {
                showSettings = false
                showLicenses = true
            },
            onAction = { action ->
                showSettings = false
                if (action == ChaparAction.DeleteAccount) confirmDelete = true else onAction(action)
            },
        )
    }

    state.report?.let { report -> ReportDialog(report, onAction) }
    state.bypass?.let { bypass -> BypassScreen(bypass, onAction) }
    state.feedback?.let { feedback -> FeedbackDialog(feedback, onAction) }

    if (showLicenses) LicensesScreen(onDismiss = { showLicenses = false })

    if (state.showRules) {
        AlertDialog(
            onDismissRequest = { onAction(ChaparAction.CloseRules) },
            title = { Text(stringResource(R.string.chapar_rules_title)) },
            text = { Text(stringResource(R.string.chapar_rules_body)) },
            confirmButton = {
                TextButton(onClick = { onAction(ChaparAction.AcceptRules) }) { Text(stringResource(R.string.chapar_rules_agree)) }
            },
            dismissButton = {
                TextButton(onClick = { onAction(ChaparAction.CloseRules) }) { Text(stringResource(R.string.chapar_cancel)) }
            },
        )
    }

    if (chooseLanguage) {
        LanguageDialog(
            current = language,
            onDismiss = { chooseLanguage = false },
            onChoose = {
                chooseLanguage = false
                if (it != language) onAction(ChaparAction.SetLanguage(it))
            },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.chapar_delete_title)) },
            text = { Text(stringResource(R.string.chapar_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onAction(ChaparAction.DeleteAccount)
                }) { Text(stringResource(R.string.chapar_delete_confirm), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.chapar_cancel)) }
            },
        )
    }
}

/** "Report a problem": what the app recorded, which the user may copy and send (no keys, addresses, or sites). */
@Composable
private fun ReportDialog(report: String, onAction: (ChaparAction) -> Unit) {
    AlertDialog(
        onDismissRequest = { onAction(ChaparAction.CloseReport) },
        title = { Text(stringResource(R.string.chapar_report_title)) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.chapar_report_body), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                Text(report, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            }
        },
        confirmButton = {
            TextButton(onClick = { onAction(ChaparAction.CopyReport) }) { Text(stringResource(R.string.chapar_report_copy)) }
        },
        dismissButton = {
            TextButton(onClick = { onAction(ChaparAction.CloseReport) }) { Text(stringResource(R.string.chapar_report_close)) }
        },
    )
}

/** The licence texts of everything in the app: two pages in the assets (core/licenses.py), shown without scripts. */
@Composable
private fun LicensesScreen(onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 4.dp),
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close_24dp),
                            contentDescription = stringResource(R.string.chapar_report_close),
                        )
                    }
                    Text(
                        text = stringResource(R.string.chapar_licenses),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                }
                AndroidView(
                    factory = { context ->
                        WebView(context).apply {
                            settings.blockNetworkLoads = true // only the two pages in the app
                            loadUrl("file:///android_asset/licenses.html")
                        }
                    },
                    onRelease = WebView::destroy,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * "Apps that skip the VPN" (D-047): the chosen apps use the phone's own connection and real address. A full
 * screen in the style of app pickers in well-known apps: a short warning, search, the chosen apps first with a
 * count and "Clear all", every app with its icon and a switch, and one large Save button within thumb reach.
 */
@Composable
private fun BypassScreen(state: BypassState, onAction: (ChaparAction) -> Unit) {
    Dialog(
        onDismissRequest = { onAction(ChaparAction.CloseBypass) },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val colors = MaterialTheme.colorScheme
        val extras = LocalChaparColors.current
        Surface(color = colors.background, contentColor = colors.onBackground, modifier = Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .imePadding()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .padding(horizontal = 4.dp),
                ) {
                    IconButton(onClick = { onAction(ChaparAction.CloseBypass) }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close_24dp),
                            contentDescription = stringResource(R.string.chapar_report_close),
                        )
                    }
                    Text(
                        text = stringResource(R.string.chapar_bypass_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .weight(1f)
                            .semantics { heading() },
                    )
                }
                if (state.loading) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                } else {
                    val chosen = state.visibleChosen
                    val others = state.visibleOthers
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        item(key = "warning") {
                            Surface(
                                color = extras.sun.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = stringResource(R.string.chapar_bypass_warning),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                )
                            }
                        }
                        item(key = "search") {
                            OutlinedTextField(
                                value = state.filter,
                                onValueChange = { onAction(ChaparAction.SetBypassFilter(it)) },
                                placeholder = { Text(stringResource(R.string.chapar_bypass_search)) },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_search_24dp), contentDescription = null) },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                            )
                        }
                        if (chosen.isNotEmpty()) {
                            item(key = "chosen-header") {
                                BypassSectionHeader(
                                    text = stringResource(R.string.chapar_bypass_selected, state.selected.size),
                                    action = stringResource(R.string.chapar_bypass_clear),
                                    onActionClick = { onAction(ChaparAction.ClearBypass) },
                                )
                            }
                            items(chosen, key = { it.packageName }) { app -> BypassRow(app, chosen = true, onAction = onAction) }
                        }
                        item(key = "others-header") { BypassSectionHeader(text = stringResource(R.string.chapar_bypass_all)) }
                        if (others.isEmpty()) {
                            item(key = "none") {
                                Text(
                                    text = stringResource(R.string.chapar_bypass_none),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 12.dp),
                                )
                            }
                        }
                        items(others, key = { it.packageName }) { app -> BypassRow(app, chosen = false, onAction = onAction) }
                    }
                }
                Button(
                    onClick = { onAction(ChaparAction.SaveBypass) },
                    enabled = !state.loading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .heightIn(min = 56.dp),
                ) { Text(stringResource(R.string.chapar_bypass_save), style = MaterialTheme.typography.titleMedium) }
            }
        }
    }
}

@Composable
private fun BypassSectionHeader(text: String, action: String? = null, onActionClick: () -> Unit = {}) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .padding(top = 10.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        if (action != null) TextButton(onClick = onActionClick) { Text(action) }
    }
}

/** One app: its icon, its name, and a switch that is on while the app skips the VPN. One focusable node. */
@Composable
private fun BypassRow(app: InstalledApp, chosen: Boolean, onAction: (ChaparAction) -> Unit) {
    val stateText = stringResource(if (chosen) R.string.chapar_bypass_on else R.string.chapar_bypass_off)
    val toggle = { onAction(ChaparAction.ToggleBypassApp(app.packageName)) }
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .heightIn(min = 60.dp)
                .toggleable(value = chosen, role = Role.Switch) { toggle() }
                .clearAndSetSemantics {
                    contentDescription = app.label
                    stateDescription = stateText
                    role = Role.Switch
                    onClick { toggle(); true }
                }
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            AppIcon(app)
            Spacer(Modifier.size(12.dp))
            Text(
                text = app.label,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.size(8.dp))
            Switch(checked = chosen, onCheckedChange = null)
        }
    }
}

@Composable
private fun AppIcon(app: InstalledApp) {
    val shape = RoundedCornerShape(10.dp)
    val icon = app.icon
    if (icon != null) {
        Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(ChaparViewModel.ICON_DP.dp).clip(shape))
    } else {
        // No icon could be read: the first letter of the name, as launchers do.
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(ChaparViewModel.ICON_DP.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.secondaryContainer),
        ) {
            Text(
                text = app.label.take(1).uppercase(),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

/** "Send a message" to the admin (D-056): a problem, an idea, or anything else. */
@Composable
private fun FeedbackDialog(state: FeedbackState, onAction: (ChaparAction) -> Unit) {
    AlertDialog(
        onDismissRequest = { onAction(ChaparAction.CloseFeedback) },
        title = { Text(stringResource(R.string.chapar_feedback_title)) },
        text = {
            Column(
                Modifier
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val kinds = FeedbackKind.entries
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    kinds.forEachIndexed { index, kind ->
                        SegmentedButton(
                            selected = kind == state.kind,
                            onClick = { onAction(ChaparAction.SetFeedbackKind(kind)) },
                            enabled = !state.sending,
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = kinds.size),
                            modifier = Modifier.heightIn(min = 48.dp),
                            label = {
                                Text(
                                    stringResource(
                                        when (kind) {
                                            FeedbackKind.PROBLEM -> R.string.chapar_feedback_kind_problem
                                            FeedbackKind.IDEA -> R.string.chapar_feedback_kind_idea
                                            FeedbackKind.OTHER -> R.string.chapar_feedback_kind_other
                                        }
                                    )
                                )
                            },
                        )
                    }
                }
                OutlinedTextField(
                    value = state.text,
                    onValueChange = { onAction(ChaparAction.SetFeedbackText(it)) },
                    label = { Text(stringResource(R.string.chapar_feedback_label)) },
                    supportingText = {
                        Text(stringResource(R.string.chapar_feedback_counter, state.text.length, FeedbackState.MAX_TEXT))
                    },
                    enabled = !state.sending,
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                )
                val attachLabel = stringResource(R.string.chapar_feedback_attach)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(value = state.attachReport, enabled = !state.sending, role = Role.Checkbox) {
                            onAction(ChaparAction.SetFeedbackReport(it))
                        },
                ) {
                    Checkbox(checked = state.attachReport, onCheckedChange = null, enabled = !state.sending)
                    Spacer(Modifier.size(8.dp))
                    Column {
                        Text(attachLabel, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            stringResource(R.string.chapar_feedback_attach_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(
                    stringResource(R.string.chapar_feedback_privacy),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            if (state.sending) {
                CircularProgressIndicator(Modifier.size(24.dp))
            } else {
                TextButton(onClick = { onAction(ChaparAction.SendFeedback) }, enabled = state.canSend) {
                    Text(stringResource(R.string.chapar_feedback_send))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { onAction(ChaparAction.CloseFeedback) }, enabled = !state.sending) {
                Text(stringResource(R.string.chapar_cancel))
            }
        },
    )
}

/** The app's language (D-057): the phone's language, English, or Persian. Each name is shown in its own language. */
@Composable
private fun LanguageDialog(current: ChaparLanguage, onDismiss: () -> Unit, onChoose: (ChaparLanguage) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.chapar_language_title)) },
        text = {
            Column {
                ChaparLanguage.entries.forEach { option ->
                    val name = languageName(option)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(selected = option == current, role = Role.RadioButton) { onChoose(option) },
                    ) {
                        RadioButton(selected = option == current, onClick = null)
                        Spacer(Modifier.size(8.dp))
                        Text(name, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.chapar_cancel)) } },
    )
}

@Composable
private fun languageName(language: ChaparLanguage): String = stringResource(
    when (language) {
        ChaparLanguage.SYSTEM -> R.string.chapar_language_system
        ChaparLanguage.ENGLISH -> R.string.chapar_language_en
        ChaparLanguage.PERSIAN -> R.string.chapar_language_fa
    }
)

@Composable
private fun CenteredProgress() {
    Box(Modifier.fillMaxWidth().padding(top = 120.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
private fun accountErrorText(error: AccountError): String = stringResource(
    when (error) {
        AccountError.NETWORK -> R.string.chapar_error_network
        AccountError.GMAIL_ONLY -> R.string.chapar_error_gmail_only
        AccountError.SIGNUP_CLOSED -> R.string.chapar_error_signup_closed
        AccountError.NICKNAME_TAKEN -> R.string.chapar_error_nickname_taken
        AccountError.INVALID_NICKNAME -> R.string.chapar_error_invalid_nickname
        AccountError.DISABLED -> R.string.chapar_account_disabled
        AccountError.RATE_LIMITED -> R.string.chapar_error_rate_limited
        AccountError.SERVER_BUSY -> R.string.chapar_error_server_busy
        AccountError.INSECURE -> R.string.chapar_error_insecure
        AccountError.LINK_REFUSED -> R.string.chapar_connect_failed
        AccountError.FEEDBACK_LIMIT -> R.string.chapar_error_feedback_limit
        AccountError.SIGNED_OUT, AccountError.FAILED -> R.string.chapar_error_failed
    }
)

@Composable
private fun Notice(text: String, error: Boolean = true) {
    Surface(
        color = if (error) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
        contentColor = if (error) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Text(text = text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp))
    }
}

/** The problem in a few words, in place of "Connecting…" or "Could not connect" (D-089). */
private fun serverTitle(status: ServerStatus): Int = when (status) {
    ServerStatus.MAINTENANCE -> R.string.chapar_server_maintenance
    ServerStatus.TROUBLE -> R.string.chapar_server_trouble
    ServerStatus.UNREACHABLE -> R.string.chapar_server_unreachable
    ServerStatus.PHONE_OFFLINE -> R.string.chapar_server_phone_offline
    ServerStatus.ONLINE, ServerStatus.UNKNOWN -> R.string.chapar_server_online
}

/** What it means and what to do. */
private fun serverHint(status: ServerStatus): Int = when (status) {
    ServerStatus.MAINTENANCE -> R.string.chapar_server_maintenance_hint
    ServerStatus.TROUBLE -> R.string.chapar_server_trouble_hint
    ServerStatus.UNREACHABLE -> R.string.chapar_server_unreachable_hint
    ServerStatus.PHONE_OFFLINE, ServerStatus.ONLINE, ServerStatus.UNKNOWN -> R.string.chapar_failed_hint
}

/** A newer version is ready (D-086). The button downloads it in the browser; the user installs it. */
@Composable
private fun UpdateCard(update: AppUpdate, onAction: (ChaparAction) -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                text = stringResource(R.string.chapar_update_title, update.version),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            Text(stringResource(R.string.chapar_update_body), style = MaterialTheme.typography.bodyMedium)
            Button(
                onClick = { onAction(ChaparAction.DownloadUpdate) },
                modifier = Modifier.align(Alignment.End).padding(top = 8.dp).heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.chapar_update_action)) }
        }
    }
}

@Composable
private fun TopBar(onSettings: () -> Unit, settingsEnabled: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SunMark(Modifier.size(32.dp))
        Spacer(Modifier.size(10.dp))
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = onSettings,
            enabled = settingsEnabled,
            modifier = if (settingsEnabled) Modifier.glass(CircleShape, 24.dp, LocalChaparColors.current) else Modifier,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_settings_24dp),
                contentDescription = stringResource(R.string.chapar_settings),
            )
        }
    }
}

@Composable
private fun SignInContent(busy: Boolean, error: AccountError?, onAction: (ChaparAction) -> Unit) {
    Column(
        modifier = Modifier
            .widthIn(max = 480.dp)
            .padding(top = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(96.dp).glass(RoundedCornerShape(30.dp), 30.dp, LocalChaparColors.current),
        ) { SunMark(Modifier.size(60.dp)) }
        Text(
            text = stringResource(R.string.chapar_welcome_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.chapar_welcome_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (error != null) Notice(accountErrorText(error))
        Spacer(Modifier.height(4.dp))
        // Users connect only through this app after signing in with a verified Gmail account (D-041, D-042).
        if (busy) {
            CircularProgressIndicator()
        } else {
            Button(
                onClick = { onAction(ChaparAction.SignIn) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.chapar_sign_in), style = MaterialTheme.typography.titleMedium) }
        }
        Text(
            text = stringResource(R.string.chapar_privacy_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun NicknameContent(busy: Boolean, error: AccountError?, onAction: (ChaparAction) -> Unit) {
    var nickname by rememberSaveable { mutableStateOf("") }
    Column(
        modifier = Modifier
            .widthIn(max = 480.dp)
            .padding(top = 32.dp)
            .imePadding(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = stringResource(R.string.chapar_nickname_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = stringResource(R.string.chapar_nickname_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val fieldError = error == AccountError.NICKNAME_TAKEN || error == AccountError.INVALID_NICKNAME
        OutlinedTextField(
            value = nickname,
            onValueChange = { nickname = it.take(20) },
            label = { Text(stringResource(R.string.chapar_nickname_label)) },
            supportingText = {
                Text(if (fieldError) accountErrorText(error!!) else stringResource(R.string.chapar_nickname_hint))
            },
            isError = fieldError,
            singleLine = true,
            enabled = !busy,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onAction(ChaparAction.SubmitNickname(nickname.trim())) }),
            modifier = Modifier.fillMaxWidth(),
        )
        if (error != null && !fieldError) Notice(accountErrorText(error))
        if (busy) {
            CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
        } else {
            Button(
                onClick = { onAction(ChaparAction.SubmitNickname(nickname.trim())) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.chapar_continue), style = MaterialTheme.typography.titleMedium) }
            TextButton(
                onClick = { onAction(ChaparAction.CancelNickname) },
                modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.chapar_cancel)) }
        }
    }
}

@Composable
private fun HomeContent(state: ChaparUiState, account: AccountState.SignedIn, onAction: (ChaparAction) -> Unit) {
    val connection = state.connection
    val problem = state.serverProblem
    val statusText = stringResource(
        if (problem != null) serverTitle(problem) else when (connection) {
            ConnectionState.Disconnected -> R.string.chapar_status_disconnected
            ConnectionState.Connecting -> R.string.chapar_status_connecting
            ConnectionState.Connected -> when (state.tunnel) {
                TunnelHealth.CHECKING -> R.string.chapar_status_checking
                TunnelHealth.DEAD -> R.string.chapar_status_no_internet
                // IRAN_ONLY is a working connection: the title stays, the notice below the button explains (D-092).
                TunnelHealth.UNKNOWN, TunnelHealth.OK, TunnelHealth.IRAN_ONLY -> R.string.chapar_status_connected
            }
            ConnectionState.Disconnecting -> R.string.chapar_status_disconnecting
            is ConnectionState.Failed -> R.string.chapar_status_failed
        }
    )
    val busy = connection == ConnectionState.Connecting || connection == ConnectionState.Disconnecting

    Column(
        modifier = Modifier.widthIn(max = 480.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(24.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            // The words say the same; the dot only makes it quick to see.
            Box(
                Modifier.size(10.dp).clip(CircleShape).background(
                    if (problem != null) MaterialTheme.colorScheme.error else when (connection) {
                        ConnectionState.Connected -> when (state.tunnel) {
                            TunnelHealth.DEAD -> MaterialTheme.colorScheme.error
                            TunnelHealth.CHECKING -> LocalChaparColors.current.sun
                            TunnelHealth.UNKNOWN, TunnelHealth.OK, TunnelHealth.IRAN_ONLY -> LocalChaparColors.current.ok
                        }
                        ConnectionState.Connecting, ConnectionState.Disconnecting -> LocalChaparColors.current.sun
                        is ConnectionState.Failed -> MaterialTheme.colorScheme.error
                        ConnectionState.Disconnected -> MaterialTheme.colorScheme.outline
                    }
                )
            )
            Spacer(Modifier.size(10.dp))
            Text(
                text = statusText,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f, fill = false).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Spacer(Modifier.height(28.dp))
        PowerButton(
            connection = connection,
            // While connecting, a tap cancels; only "disconnecting" cannot be interrupted.
            enabled = connection != ConnectionState.Disconnecting && !state.busy &&
                (state.canConnect || state.isRunning || connection == ConnectionState.Connecting),
            onClick = { onAction(ChaparAction.ToggleConnection) },
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(
                when {
                    connection == ConnectionState.Connecting -> R.string.chapar_hint_cancel
                    busy -> R.string.chapar_hint_wait
                    state.isRunning -> R.string.chapar_hint_disconnect
                    else -> R.string.chapar_hint_connect
                }
            ),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (connection == ConnectionState.Disconnected && state.server == ServerStatus.ONLINE) {
            Text(
                text = stringResource(R.string.chapar_server_online),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        // With a dead tunnel the card below says it, next to "Try again".
        if (connection != ConnectionState.Connected && (problem != null || connection is ConnectionState.Failed)) {
            Spacer(Modifier.height(16.dp))
            Notice(stringResource(problem?.let(::serverHint) ?: R.string.chapar_failed_hint))
        }
        val iranOnly = state.tunnel == TunnelHealth.IRAN_ONLY
        if (connection == ConnectionState.Connected && (iranOnly || state.tunnel == TunnelHealth.DEAD)) {
            val textColor = if (iranOnly) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer
            Spacer(Modifier.height(16.dp))
            Surface(
                color = if (iranOnly) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
                contentColor = textColor,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Text(
                        text = if (iranOnly) stringResource(R.string.chapar_iran_only_hint) else
                            stringResource(R.string.chapar_vpn_stays_on) + " " +
                                stringResource(problem?.let(::serverHint) ?: R.string.chapar_no_internet_hint),
                        style = paragraphStyle(),
                        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    TextButton(
                        onClick = { onAction(ChaparAction.RetryTunnelCheck) },
                        colors = ButtonDefaults.textButtonColors(contentColor = textColor),
                        modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.chapar_action_retry)) }
                }
            }
        }
        if (connection == ConnectionState.Connected) {
            Spacer(Modifier.height(24.dp))
            ConnectionCard(state.exit, state.traffic)
        }
        Spacer(Modifier.height(if (connection == ConnectionState.Connected) 12.dp else 32.dp))
        Glass {
            Text(
                text = stringResource(R.string.chapar_iran_note),
                style = paragraphStyle(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            )
        }
        account.info?.let { info ->
            Spacer(Modifier.height(24.dp))
            // Digits and month names in the screen's language (Persian digits in Persian).
            val locale = LocalConfiguration.current.locales[0]
            when (info.status) {
                "over_quota" -> Notice(stringResource(R.string.chapar_usage_over, ChaparAccount.resetDay(info, locale)))
                "disabled" -> Notice(stringResource(R.string.chapar_account_disabled))
                else -> if (!info.unlimited) Text(
                    text = stringResource(
                        R.string.chapar_usage_line,
                        ChaparAccount.gigabytesLeft(info, locale),
                        ChaparAccount.resetDay(info, locale),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun PowerButton(connection: ConnectionState, enabled: Boolean, onClick: () -> Unit) {
    val extras = LocalChaparColors.current
    val colors = MaterialTheme.colorScheme
    val working = connection == ConnectionState.Connecting || connection == ConnectionState.Disconnecting
    // The ring fills once when the VPN connects. Both moves follow Android's animation setting.
    val filled by animateFloatAsState(if (connection == ConnectionState.Connected) 1f else 0f, tween(900), label = "ring")
    val turn = if (!working) null else rememberInfiniteTransition(label = "turn").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing)),
        label = "turnAngle",
    )
    val label = stringResource(
        when (connection) {
            ConnectionState.Connected, ConnectionState.Disconnecting -> R.string.chapar_action_disconnect
            ConnectionState.Connecting -> R.string.chapar_action_cancel
            else -> R.string.chapar_action_connect
        }
    )
    val status = stringResource(
        when (connection) {
            ConnectionState.Connected -> R.string.chapar_status_connected
            ConnectionState.Connecting -> R.string.chapar_status_connecting
            ConnectionState.Disconnecting -> R.string.chapar_status_disconnecting
            is ConnectionState.Failed -> R.string.chapar_status_failed
            ConnectionState.Disconnected -> R.string.chapar_status_disconnected
        }
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(208.dp)
            .glass(CircleShape, 104.dp, extras)
            .drawBehind {
                drawRing(extras.track, 0f, 360f)
                when {
                    connection is ConnectionState.Failed -> drawRing(colors.error, 0f, 360f)
                    turn != null -> drawRing(extras.sun, turn.value, 100f)
                    filled > 0f -> drawDawn(extras.dawn, filled)
                }
            }
            .padding(40.dp)
            .softShadow(64.dp, extras.shadow)
            .clip(CircleShape)
            .background(extras.panel)
            .border(1.dp, extras.glassEdge, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                role = Role.Button
                contentDescription = label
                stateDescription = status
                if (enabled) onClick(label) { onClick(); true } else disabled()
            },
    ) {
        PowerGlyph(
            color = if (connection is ConnectionState.Failed) colors.error else colors.primary,
            modifier = Modifier.size(52.dp),
        )
    }
}

/** A see-through card. Its content keeps the screen's text colors, checked on both themes. */
@Composable
private fun Glass(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth().glass(RoundedCornerShape(CARD), CARD, LocalChaparColors.current)) { content() }
}

private val CARD = 26.dp

/** Glass: clearer at the bottom, a lit edge, and a soft shadow around it, never under it. [corner] is that of [shape]. */
private fun Modifier.glass(shape: Shape, corner: Dp, extras: ChaparColors): Modifier = this
    .softShadow(corner, extras.shadow)
    .clip(shape)
    .background(Brush.verticalGradient(listOf(extras.glass, extras.glass.copy(alpha = extras.glass.alpha * 0.7f))))
    .border(1.dp, Brush.verticalGradient(listOf(extras.glassEdge, extras.glassEdge.copy(alpha = extras.glassEdge.alpha * 0.4f))), shape)

/**
 * A wide, faint shadow made of rings, drawn only outside the shape. Android's own elevation shadow shows through
 * see-through surfaces, and blurred shadows need Android 9.
 */
private fun Modifier.softShadow(corner: Dp, color: Color): Modifier = drawBehind {
    val inside = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(corner.toPx()))) }
    val drop = 5.dp.toPx()
    clipPath(inside, ClipOp.Difference) {
        for (step in 1..9) {
            val out = step * 2.dp.toPx()
            drawRoundRect(
                color = color.copy(alpha = 0.016f),
                topLeft = Offset(-out, drop - out),
                size = Size(size.width + 2 * out, size.height + 2 * out),
                cornerRadius = CornerRadius(corner.toPx() + out),
            )
        }
    }
}

/** Part of the ring around the power button, clockwise from the top. */
private fun DrawScope.drawRing(color: Color, from: Float, sweep: Float, cap: StrokeCap = StrokeCap.Round) {
    val width = 14.dp.toPx()
    val inset = 14.dp.toPx() + width / 2
    drawArc(color, from - 90f, sweep, false, Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset), style = Stroke(width, cap = cap))
}

/** The full ring in steps of the dawn sky. */
private fun DrawScope.drawDawn(colors: List<Color>, filled: Float) {
    val step = 360f / colors.size
    val end = 360f * filled
    colors.forEachIndexed { index, color ->
        val from = index * step
        if (from < end) drawRing(color, from, minOf(step, end - from) + 0.4f, StrokeCap.Butt)
    }
}

/** Longer texts: both edges straight; hyphens keep the gaps between words small on a narrow phone. */
@Composable
private fun paragraphStyle() = MaterialTheme.typography.bodyMedium.copy(
    textAlign = TextAlign.Justify, lineBreak = LineBreak.Paragraph, hyphens = Hyphens.Auto
)

/** While connected: a welcome to the city of the exit, the speed now, and the totals of this connection (D-080). */
@Composable
private fun ConnectionCard(exit: ExitCountry?, traffic: TrafficView) {
    val locale = LocalConfiguration.current.locales[0]
    Glass {
        Column {
            Column(
                Modifier
                    .fillMaxWidth()
                    .softShadow(CARD, LocalChaparColors.current.shadow)
                    .clip(RoundedCornerShape(CARD))
                    .background(LocalChaparColors.current.panel)
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .semantics(mergeDescendants = true) {},
            ) {
                val country = exit?.code?.let { Locale("", it).getDisplayCountry(locale) }.orEmpty()
                Text(
                    text = when {
                        exit == null -> stringResource(R.string.chapar_place_waiting)
                        country.isEmpty() -> stringResource(R.string.chapar_place_unknown)
                        // The country is measured. The city is that of our server in Iran, so it is only named there.
                        exit.code == "IR" -> stringResource(R.string.chapar_place_welcome, stringResource(R.string.chapar_exit_city))
                        else -> stringResource(R.string.chapar_place_welcome, country)
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                if (country.isNotEmpty()) Text(
                    text = stringResource(R.string.chapar_place_country, country),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Row(Modifier.height(IntrinsicSize.Min).padding(horizontal = 20.dp, vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                val colors = LocalChaparColors.current
                TrafficColumn(R.drawable.ic_chapar_down_24dp, R.string.chapar_download, colors.download, traffic.downPerSecond, traffic.downTotal, locale, Modifier.weight(1f))
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                TrafficColumn(R.drawable.ic_chapar_up_24dp, R.string.chapar_upload, colors.upload, traffic.upPerSecond, traffic.upTotal, locale, Modifier.weight(1f))
            }
        }
    }
}

/** One direction: name, speed, total. One node for TalkBack, and no live region: the numbers change every second. */
@Composable
private fun TrafficColumn(icon: Int, name: Int, color: Color, perSecond: Long, total: Long, locale: Locale, modifier: Modifier) {
    val speed = ByteText.of(perSecond, locale)
    val sum = ByteText.of(total, locale)
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(6.dp))
            Text(stringResource(name), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            text = speed.number,
            color = color,
            style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = stringResource(
                when (speed.unit) {
                    ByteUnit.KB -> R.string.chapar_speed_kb
                    ByteUnit.MB -> R.string.chapar_speed_mb
                    ByteUnit.GB -> R.string.chapar_speed_gb
                }
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(
                when (sum.unit) {
                    ByteUnit.KB -> R.string.chapar_total_kb
                    ByteUnit.MB -> R.string.chapar_total_mb
                    ByteUnit.GB -> R.string.chapar_total_gb
                },
                sum.number,
            ),
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** The quiet light behind the glass: warm at the top, cool at the bottom. */
@Composable
private fun Backdrop() {
    val extras = LocalChaparColors.current
    val background = MaterialTheme.colorScheme.background
    Canvas(Modifier.fillMaxSize()) {
        drawRect(background)
        fun light(color: Color, x: Float, y: Float) {
            val center = Offset(size.width * x, size.height * y)
            val reach = size.width * 0.95f
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.75f), color.copy(alpha = 0f)), center, reach), reach, center)
        }
        light(extras.glow, 0.85f, 0.08f)
        light(extras.glowCool, 0.1f, 0.85f)
    }
}

@OptIn(ExperimentalMaterial3Api::class) // ModalBottomSheet; reevaluate when it is stable in the pinned Compose BOM.
@Composable
private fun SettingsSheet(
    nickname: String,
    versionName: String,
    language: ChaparLanguage,
    accountActionsEnabled: Boolean,
    onDismiss: () -> Unit,
    onChooseLanguage: () -> Unit,
    onShowLicenses: () -> Unit,
    onAction: (ChaparAction) -> Unit,
) {
    // Without the half-open stop and without the stretch at the ends of the list, one pull down closes the sheet. The title
    // row stays in place while the list scrolls, so the sheet can be pulled or closed there from any position.
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
        ) {
            Text(
                text = stringResource(R.string.chapar_settings),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { scope.launch { sheet.hide() }.invokeOnCompletion { if (!sheet.isVisible) onDismiss() } }) {
                Icon(painter = painterResource(R.drawable.ic_close_24dp), contentDescription = stringResource(R.string.chapar_report_close))
            }
        }
        Column(
            Modifier
                .verticalScroll(rememberScrollState(), overscrollEffect = null)
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            val itemColors = ListItemDefaults.colors(containerColor = Color.Transparent)
            ListItem(
                headlineContent = { Text(stringResource(R.string.chapar_signed_in_as, nickname)) },
                colors = itemColors,
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.chapar_bypass_title)) },
                supportingContent = { Text(stringResource(R.string.chapar_bypass_note)) },
                colors = itemColors,
                modifier = Modifier.clickable(role = Role.Button) { onAction(ChaparAction.OpenBypass) },
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.chapar_always_on_title)) },
                supportingContent = { Text(stringResource(R.string.chapar_always_on_note)) },
                colors = itemColors,
                modifier = Modifier.clickable(role = Role.Button) { onAction(ChaparAction.OpenVpnSettings) },
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.chapar_language_title)) },
                supportingContent = { Text(languageName(language)) },
                colors = itemColors,
                modifier = Modifier.clickable(role = Role.Button, onClick = onChooseLanguage),
            )
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            ListItem(
                headlineContent = { Text(stringResource(R.string.chapar_feedback_title)) },
                supportingContent = { Text(stringResource(R.string.chapar_feedback_note)) },
                colors = itemColors,
                modifier = Modifier.clickable(role = Role.Button) { onAction(ChaparAction.OpenFeedback) },
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.chapar_report_problem)) },
                supportingContent = { Text(stringResource(R.string.chapar_report_problem_note)) },
                colors = itemColors,
                modifier = Modifier.clickable(role = Role.Button) { onAction(ChaparAction.OpenReport) },
            )
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            ListItem(
                overlineContent = { Text(stringResource(R.string.chapar_settings_about)) },
                headlineContent = { Text(stringResource(R.string.chapar_about_version, versionName)) },
                supportingContent = { Text(stringResource(R.string.chapar_about_license)) },
                colors = itemColors,
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.chapar_licenses)) },
                colors = itemColors,
                modifier = Modifier.clickable(role = Role.Button) { onShowLicenses() },
            )
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            // Account actions come last, so they are not tapped by mistake. They wait while a connection is being set up
            // or taken down.
            ListItem(
                headlineContent = { Text(stringResource(R.string.chapar_sign_out)) },
                colors = itemColors,
                modifier = Modifier.clickable(enabled = accountActionsEnabled, role = Role.Button) { onAction(ChaparAction.SignOut) },
            )
            ListItem(
                headlineContent = {
                    Text(
                        stringResource(R.string.chapar_delete_account),
                        color = if (accountActionsEnabled) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                colors = itemColors,
                modifier = Modifier.clickable(enabled = accountActionsEnabled, role = Role.Button) { onAction(ChaparAction.DeleteAccount) },
            )
        }
    }
}

/** The Chapar mark: a half sun on the horizon with three short rays (32-unit grid, as in the web logo). */
@Composable
fun SunMark(modifier: Modifier = Modifier) {
    val sun = LocalChaparColors.current.sun
    val horizon = MaterialTheme.colorScheme.onBackground
    Canvas(modifier) {
        val u = size.minDimension / 32f
        fun p(x: Float, y: Float) = Offset(x * u, y * u)
        drawArc(
            color = sun,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = p(8.5f, 14f),
            size = Size(15f * u, 15f * u),
        )
        val ray = 2.5f * u
        drawLine(sun, p(16f, 4.5f), p(16f, 8.5f), ray, StrokeCap.Round)
        drawLine(sun, p(7.2f, 9.2f), p(9.8f, 11.8f), ray, StrokeCap.Round)
        drawLine(sun, p(24.8f, 9.2f), p(22.2f, 11.8f), ray, StrokeCap.Round)
        drawLine(horizon, p(3.5f, 26f), p(28.5f, 26f), ray, StrokeCap.Round)
    }
}

@Composable
private fun PowerGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.minDimension
        val stroke = w * 0.09f
        val inset = stroke / 2 + w * 0.08f
        drawArc(
            color = color,
            startAngle = -60f,
            sweepAngle = 300f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(w - 2 * inset, w - 2 * inset),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawLine(color, Offset(w / 2, w * 0.06f), Offset(w / 2, w * 0.46f), stroke, StrokeCap.Round)
    }
}
