package io.github.unibluee.samsungkeyboardtweak.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShortText
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.unibluee.samsungkeyboardtweak.BuildConfig
import io.github.unibluee.samsungkeyboardtweak.Config
import io.github.unibluee.samsungkeyboardtweak.R
import io.github.unibluee.samsungkeyboardtweak.data.LocaleHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    onLanguageSelected: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { context.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE) }

    var refreshTick by remember { mutableIntStateOf(0) }
    val active = remember(refreshTick) {
        val seen = prefs.getLong(Config.KEY_HOOK_SEEN, 0L)
        seen > 0L && seen <= SystemClock.elapsedRealtime()
    }

    var restoreFlags by remember { mutableStateOf(prefs.getBoolean(Config.KEY_RESTORE_FLAGS, Config.DEFAULT_ENABLED)) }
    var bypassTranslateRegion by remember { mutableStateOf(prefs.getBoolean(Config.KEY_BYPASS_TRANSLATE_REGION, Config.DEFAULT_ENABLED)) }
    var blankTranslateInput by remember { mutableStateOf(prefs.getBoolean(Config.KEY_BLANK_TRANSLATE_INPUT, Config.DEFAULT_ENABLED)) }
    var tradChineseShortcut by remember { mutableStateOf(prefs.getBoolean(Config.KEY_TRAD_CHINESE_SHORTCUT, Config.DEFAULT_ENABLED)) }
    var expandToolbar9 by remember { mutableStateOf(prefs.getBoolean(Config.KEY_EXPAND_TOOLBAR_9, Config.DEFAULT_ENABLED)) }
    var unlimitedLanguages by remember { mutableStateOf(prefs.getBoolean(Config.KEY_UNLIMITED_LANGUAGES, Config.DEFAULT_ENABLED)) }
    var stoppingKeyboard by remember { mutableStateOf(false) }

    val currentLangTag = remember(context) { LocaleHelper.getLanguageTag(context) }
    val systemDefaultLabel = stringResource(R.string.lang_system)
    var showLanguageDialog by remember { mutableStateOf(false) }

    val forceStopOkMsg = stringResource(R.string.force_stop_ok)
    val forceStopFallbackMsg = stringResource(R.string.force_stop_fallback)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.app_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { refreshTick++ }) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.refresh)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Module Status Banner
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (active) Color(0xFFDCFCE7) else MaterialTheme.colorScheme.errorContainer
                )
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (active) Icons.Default.CheckCircle else Icons.Default.Warning,
                        contentDescription = null,
                        tint = if (active) Color(0xFF15803D) else MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = stringResource(if (active) R.string.status_active else R.string.status_inactive),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (active) Color(0xFF14532D) else MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = stringResource(
                                if (active) R.string.status_active_detail else R.string.status_inactive_detail
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (active) Color(0xFF166534) else MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            // 2. Language Switcher Card (12 Languages)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showLanguageDialog = true }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Language,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.settings_language_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = LocaleHelper.displayNameForTag(currentLangTag, systemDefaultLabel),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 3. Keyboard Tweaks Card
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    Text(
                        text = stringResource(R.string.section_tweaks),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )

                    TweakSwitchRow(
                        icon = Icons.Default.Flag,
                        title = stringResource(R.string.tweak_flags_title),
                        subtitle = stringResource(R.string.tweak_flags_desc),
                        checked = restoreFlags,
                        onCheckedChange = {
                            restoreFlags = it
                            prefs.edit().putBoolean(Config.KEY_RESTORE_FLAGS, it).apply()
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp)

                    TweakSwitchRow(
                        icon = Icons.Default.Translate,
                        title = stringResource(R.string.tweak_translate_region_title),
                        subtitle = stringResource(R.string.tweak_translate_region_desc),
                        checked = bypassTranslateRegion,
                        onCheckedChange = {
                            bypassTranslateRegion = it
                            prefs.edit().putBoolean(Config.KEY_BYPASS_TRANSLATE_REGION, it).apply()
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp)

                    TweakSwitchRow(
                        icon = Icons.AutoMirrored.Filled.ShortText,
                        title = stringResource(R.string.tweak_blank_input_title),
                        subtitle = stringResource(R.string.tweak_blank_input_desc),
                        checked = blankTranslateInput,
                        onCheckedChange = {
                            blankTranslateInput = it
                            prefs.edit().putBoolean(Config.KEY_BLANK_TRANSLATE_INPUT, it).apply()
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp)

                    TweakSwitchRow(
                        icon = Icons.Default.Tune,
                        title = stringResource(R.string.tweak_trad_shortcut_title),
                        subtitle = stringResource(R.string.tweak_trad_shortcut_desc),
                        checked = tradChineseShortcut,
                        onCheckedChange = {
                            tradChineseShortcut = it
                            prefs.edit().putBoolean(Config.KEY_TRAD_CHINESE_SHORTCUT, it).apply()
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp)

                    TweakSwitchRow(
                        icon = Icons.Default.ViewCarousel,
                        title = stringResource(R.string.tweak_expand_toolbar_title),
                        subtitle = stringResource(R.string.tweak_expand_toolbar_desc),
                        checked = expandToolbar9,
                        onCheckedChange = {
                            expandToolbar9 = it
                            prefs.edit().putBoolean(Config.KEY_EXPAND_TOOLBAR_9, it).apply()
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp)

                    TweakSwitchRow(
                        icon = Icons.Default.Language,
                        title = stringResource(R.string.tweak_unlimited_lang_title),
                        subtitle = stringResource(R.string.tweak_unlimited_lang_desc),
                        checked = unlimitedLanguages,
                        onCheckedChange = {
                            unlimitedLanguages = it
                            prefs.edit().putBoolean(Config.KEY_UNLIMITED_LANGUAGES, it).apply()
                        }
                    )
                }
            }

            // 4. Force-Stop Samsung Keyboard Control Card
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.section_module),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Button(
                        onClick = {
                            if (stoppingKeyboard) return@Button
                            stoppingKeyboard = true
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) { forceStopSamsungKeyboard() }
                                stoppingKeyboard = false
                                if (ok) {
                                    Toast.makeText(context, forceStopOkMsg, Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, forceStopFallbackMsg, Toast.LENGTH_SHORT).show()
                                    openAppInfo(context, Config.TARGET_PACKAGE)
                                }
                            }
                        },
                        enabled = !stoppingKeyboard,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.PowerSettingsNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.force_stop_btn),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // 5. About & License Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                )
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.about_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${stringResource(R.string.app_name)}  v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.about_author),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.about_license),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.about_privacy),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.settings_language_title),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                ) {
                    items(LocaleHelper.supportedLanguages, key = { it.tag }) { option ->
                        val label = if (option.tag.isEmpty()) systemDefaultLabel else option.nativeName
                        val isSelected = currentLangTag == option.tag
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    showLanguageDialog = false
                                    if (!isSelected) {
                                        onLanguageSelected(option.tag)
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = {
                                    showLanguageDialog = false
                                    if (!isSelected) {
                                        onLanguageSelected(option.tag)
                                    }
                                }
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }
}

@Composable
private fun TweakSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

private fun forceStopSamsungKeyboard(): Boolean {
    return runCatching {
        val process = ProcessBuilder("su", "-c", "am force-stop ${Config.TARGET_PACKAGE}")
            .redirectErrorStream(true)
            .start()
        process.waitFor() == 0
    }.getOrDefault(false)
}

private fun openAppInfo(context: Context, pkg: String) {
    runCatching {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:$pkg")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
