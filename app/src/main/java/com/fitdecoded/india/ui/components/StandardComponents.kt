package com.fitdecoded.india.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.ui.theme.FDRadius
import com.fitdecoded.india.util.Dates
import java.time.Instant
import java.time.ZoneOffset

enum class FDBannerTone { INFO, WARNING, ERROR }

/** Shared top header for root tab destinations (consistent alignment, title, optional subtitle, actions). */
@Composable
fun FDScreenHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        actions()
    }
}

/** Unified search field with leading Search icon, trailing Clear button, and IME Search action. */
@Composable
fun FDSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSearch: () -> Unit = {},
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder, color = FD.TextFaint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = FD.TextMuted) },
        trailingIcon = if (query.isNotEmpty()) {
            { IconButton({ onQueryChange("") }) { Icon(Icons.Default.Close, contentDescription = "Clear search", tint = FD.TextMuted) } }
        } else null,
        singleLine = true,
        shape = RoundedCornerShape(FDRadius.Field),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        colors = fieldColors(),
    )
}

/** Shared password input with visibility toggle, inline validation, and IME navigation. */
@Composable
fun FDPasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    errorText: String? = null,
    supportingText: String? = null,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: (() -> Unit)? = null,
) {
    var show by remember { mutableStateOf(false) }
    val isErr = !errorText.isNullOrBlank()
    val msg = if (isErr) errorText else supportingText
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        isError = isErr,
        supportingText = msg?.let { { Text(it, color = if (isErr) FD.Error else FD.TextMuted) } },
        modifier = modifier.fillMaxWidth(),
        colors = fieldColors(),
        shape = RoundedCornerShape(FDRadius.Field),
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onImeAction?.invoke() }, onNext = { onImeAction?.invoke() }),
        trailingIcon = {
            IconButton({ show = !show }) {
                Icon(if (show) Icons.Default.VisibilityOff else Icons.Default.Visibility, if (show) "Hide password" else "Show password", tint = FD.TextMuted)
            }
        },
    )
}

/** Unified Extended FAB with consistent Neon Lime (`#B8F36B`) fill + Charcoal (`#101719`) ink in both themes. */
@Composable
fun FDFab(text: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ExtendedFloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        containerColor = FD.AccentFill,
        contentColor = FD.OnAccentFill,
        shape = RoundedCornerShape(FDRadius.Card),
        icon = { Icon(icon, null) },
        text = { Text(text, fontWeight = FontWeight.Bold) },
    )
}

/** Accessible full-row setting navigation row (`minHeight >= 56dp`). */
@Composable
fun FDSettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    iconTint: Color = FD.Accent,
    trailing: @Composable () -> Unit = { Icon(Icons.Default.ChevronRight, null, tint = FD.TextFaint) },
    onClick: (() -> Unit)? = null,
) {
    FDCard(onClick = onClick, padding = 14.dp) {
        Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = iconTint, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                if (!subtitle.isNullOrBlank()) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                }
            }
            trailing()
        }
    }
}

/** Full-row toggleable switch setting (`>= 48dp` target with Switch role semantics). */
@Composable
fun FDSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(enabled = enabled, role = Role.Switch) { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = FD.Accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(checkedTrackColor = FD.AccentFill, checkedThumbColor = FD.OnAccentFill),
        )
    }
}

/** Inline banner for info, warning, or actionable errors. */
@Composable
fun FDBanner(
    title: String,
    message: String? = null,
    tone: FDBannerTone = FDBannerTone.INFO,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val tint = when (tone) {
        FDBannerTone.INFO -> FD.Accent
        FDBannerTone.WARNING -> FD.Warning
        FDBannerTone.ERROR -> FD.Error
    }
    val icon = when (tone) {
        FDBannerTone.INFO -> Icons.Default.Info
        FDBannerTone.WARNING -> Icons.Default.Warning
        FDBannerTone.ERROR -> Icons.Default.ErrorOutline
    }
    FDCard(modifier = modifier, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = tint)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = tint)
                if (!message.isNullOrBlank()) {
                    Text(message, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                }
            }
            if (actionLabel != null && onAction != null) {
                TextButton(onClick = onAction) { Text(actionLabel, color = FD.Accent, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

/** Reusable error + retry card for failed loads/network calls. */
@Composable
fun FDErrorState(title: String, message: String, retryLabel: String = "Try again", onRetry: () -> Unit) {
    FDCard(padding = 16.dp) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.ErrorOutline, null, tint = FD.Error, modifier = Modifier.size(36.dp))
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = FD.Text)
            Text(message, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(12.dp))
            PrimaryButton(retryLabel, onRetry)
        }
    }
}

/** Unified step progress header for multi-step flows. */
@Composable
fun FDStepProgress(step: Int, totalSteps: Int, label: String? = null, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        LinearProgressIndicator(
            progress = { (step.toFloat() / totalSteps.coerceAtLeast(1)).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
            color = FD.AccentFill,
            trackColor = FD.Border,
        )
        Text(label ?: "Step $step of $totalSteps", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
    }
}

/** Standard ModalBottomSheet wrapper with handle bar, title, and IME-safe padding. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FDBottomSheet(
    onDismiss: () -> Unit,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = FD.Panel,
        contentColor = FD.Text,
        shape = RoundedCornerShape(topStart = FDRadius.Sheet, topEnd = FDRadius.Sheet),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!title.isNullOrBlank()) {
                Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            }
            content()
        }
    }
}

/** Shared dialog wrapper with consistent theme surface, scrolling safety, and primary/cancel buttons. */
@Composable
fun FDDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmLabel: String = "Save",
    confirmEnabled: Boolean = true,
    onConfirm: () -> Unit,
    dismissLabel: String? = "Cancel",
    content: @Composable ColumnScope.() -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FD.Panel,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScrollSafe(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                content()
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = confirmEnabled) {
                Text(confirmLabel, color = if (confirmEnabled) FD.Accent else FD.TextFaint, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = dismissLabel?.let { lbl ->
            { TextButton(onClick = onDismiss) { Text(lbl, color = FD.TextMuted) } }
        },
    )
}

/** Shared M3 DatePickerDialog with explicit Cancel + OK actions. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FDDatePickerDialog(
    initialDay: Long,
    allowFuture: Boolean = false,
    onSelect: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = Dates.startOfDayMillis(initialDay) + 12 * 3_600_000,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = allowFuture || utcTimeMillis <= System.currentTimeMillis()
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton({
                state.selectedDateMillis?.let { ms ->
                    val chosen = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                    onSelect(chosen)
                }
                onDismiss()
            }) { Text("OK", color = FD.Accent, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onDismiss) { Text("Cancel", color = FD.TextMuted) }
        },
    ) { DatePicker(state) }
}

/** Shared M3 TimePickerDialog with explicit title, Cancel, and OK buttons. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FDTimePickerDialog(
    title: String = "Choose time",
    initialHour: Int,
    initialMinute: Int,
    is24Hour: Boolean = true,
    onSelect: (Int, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberTimePickerState(initialHour.coerceIn(0, 23), initialMinute.coerceIn(0, 59), is24Hour)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FD.Panel,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = { TimePicker(state) },
        confirmButton = {
            TextButton({
                onSelect(state.hour, state.minute)
                onDismiss()
            }) { Text("OK", color = FD.Accent, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onDismiss) { Text("Cancel", color = FD.TextMuted) }
        },
    )
}

/** Lazy-list equivalent of [ScreenScaffold] for long directories and large catalogs. */
@Composable
fun LazyScreenScaffold(
    title: String,
    onBack: (() -> Unit)?,
    actions: @Composable RowScope.() -> Unit = {},
    fab: @Composable () -> Unit = {},
    bottomPadding: Dp = 96.dp,
    content: LazyListScope.() -> Unit,
) {
    Scaffold(topBar = { FDTopBar(title, onBack, actions) }, floatingActionButton = fab, containerColor = FD.Clear) { pad ->
        LazyColumn(
            modifier = Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}
