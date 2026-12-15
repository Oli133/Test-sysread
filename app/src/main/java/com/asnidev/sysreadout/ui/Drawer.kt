package com.asnidev.sysreadout.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.asnidev.sysreadout.apps.AppEntry
import com.asnidev.sysreadout.apps.ContactEntry
import com.asnidev.sysreadout.apps.ShortcutEntry
import com.asnidev.sysreadout.data.ContactAction
import com.asnidev.sysreadout.data.CustomFontInfo
import com.asnidev.sysreadout.data.LauncherPrefs
import com.asnidev.sysreadout.data.Theme
import com.asnidev.sysreadout.data.UsageRecord
import kotlinx.coroutines.delay

private sealed interface DrawerTarget {
    data class App(val entry: AppEntry) : DrawerTarget
    data class Shortcut(val entry: ShortcutEntry) : DrawerTarget
    data class Contact(val entry: ContactEntry) : DrawerTarget
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Drawer(
    prefs: LauncherPrefs,
    theme: Theme,
    customFonts: List<CustomFontInfo>,
    apps: List<AppEntry>,
    shortcuts: List<ShortcutEntry>,
    contacts: List<ContactEntry>,
    history: Map<String, UsageRecord>,
    appLabel: (AppEntry) -> String,
    onLaunchApp: (AppEntry) -> Unit,
    onLaunchShortcut: (ShortcutEntry) -> Unit,
    onOpenContact: (ContactEntry, ContactAction) -> Unit,
    onPinApp: (String) -> Boolean,
    onUnpinApp: (String) -> Unit,
    onRenameApp: (String, String) -> Unit,
    onHideApp: (String) -> Unit,
    onUninstallApp: (AppEntry) -> Unit,
    onAppInfo: (AppEntry) -> Unit,
    onRemoveShortcut: (ShortcutEntry) -> Unit,
    onHideContact: (String) -> Unit,
    onToast: (String) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var menuTarget by remember { mutableStateOf<DrawerTarget?>(null) }
    var renamingApp by remember { mutableStateOf<AppEntry?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }

    BackHandler {
        if (query.isNotEmpty()) query = "" else onClose()
    }

    LaunchedEffect(prefs.autoKeyboard) {
        if (prefs.autoKeyboard) {
            delay(50)
            runCatching { focusRequester.requestFocus() }
        }
    }

    val q = normalizeSearch(query.trim())
    val now = remember { System.currentTimeMillis() }

    val visibleApps = remember(apps, prefs.hidden) { apps.filterNot { it.key in prefs.hidden } }
    val appSearchables = remember(visibleApps, prefs.renames) {
        visibleApps.associate { it.key to Searchable(appLabel(it)) }
    }
    val linkSearchables = remember(shortcuts) {
        shortcuts.associate { it.key to Searchable(it.label) }
    }
    val contactSearchables = remember(contacts) {
        contacts.associate { it.id to Searchable(it.name, it.number, it.aliases) }
    }

    val weightOf: ((String) -> Double)? = remember(prefs.sortByHistory, history) {
        if (!prefs.sortByHistory) null
        else { k -> history[k]?.weightAt(now) ?: 0.0 }
    }

    val foundApps = remember(visibleApps, q, appSearchables, weightOf) {
        searchFind(visibleApps, q, { appSearchables[it.key] ?: Searchable(it.label) }, weightOf?.let { w -> { a -> w("app:${a.key}") } })
    }
    val foundLinks = remember(shortcuts, q, linkSearchables, weightOf) {
        val base = if (q.isEmpty()) shortcuts.filter { it.pinned } else shortcuts
        searchFind(base, q, { linkSearchables[it.key] ?: Searchable(it.label) }, weightOf?.let { w -> { s -> w("sc:${s.key}") } })
    }
    val foundContacts = remember(contacts, q, prefs.searchContacts, prefs.hiddenContacts, contactSearchables) {
        if (q.isEmpty() || !prefs.searchContacts) SearchResults(emptyList(), false)
        else searchFind(contacts.filterNot { it.lookupKey in prefs.hiddenContacts }, q, { contactSearchables[it.id] ?: Searchable(it.name) })
    }

    val frequent = remember(q, weightOf, visibleApps, shortcuts) {
        if (q.isNotEmpty() || weightOf == null) emptyList()
        else {
            val appItems = visibleApps.map { Triple(DrawerTarget.App(it), appLabel(it), weightOf("app:${it.key}")) }
            val scItems = shortcuts.filter { it.pinned }.map { Triple(DrawerTarget.Shortcut(it), it.label, weightOf("sc:${it.key}")) }
            (appItems + scItems).filter { it.third >= 0.5 }.sortedByDescending { it.third }.take(6)
        }
    }

    val anyStrong = (foundApps.items.isNotEmpty() && !foundApps.fuzzy) ||
        (foundLinks.items.isNotEmpty() && !foundLinks.fuzzy) ||
        (foundContacts.items.isNotEmpty() && !foundContacts.fuzzy)

    val results = if (foundApps.fuzzy && anyStrong) emptyList() else foundApps.items
    val links = if (foundLinks.fuzzy && anyStrong) emptyList() else foundLinks.items
    val people = (if (foundContacts.fuzzy && anyStrong) emptyList() else foundContacts.items).take(20)
    val onlyGuesses = !anyStrong
    val trimmed = query.trim()
    val offerWeb = prefs.webSearch && q.isNotEmpty() && onlyGuesses

    fun openGoogleSearch() {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=${Uri.encode(trimmed)}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
        onClose()
    }

    LaunchedEffect(prefs.autoLaunch, q, onlyGuesses, results.size, links.size, people.size) {
        if (prefs.autoLaunch && q.isNotEmpty() && !onlyGuesses) {
            val total = results.size + links.size + people.size
            if (total == 1) {
                delay(60)
                when {
                    results.isNotEmpty() -> onLaunchApp(results.first())
                    links.isNotEmpty() -> onLaunchShortcut(links.first())
                    people.isNotEmpty() -> onOpenContact(people.first(), prefs.contactAction)
                }
            }
        }
    }

    val drawerStyle = buildTextStyle(theme.drawer, customFonts)
    val accent = Color(theme.accent)
    val dim = Color(theme.drawer.color).copy(alpha = 0.45f)

    val topLabel = results.firstOrNull()?.let(appLabel)
        ?: links.firstOrNull()?.label
        ?: people.firstOrNull()?.name
    val completion = topLabel?.let { searchCompletion(it, query) }
    val ghost = when {
        topLabel == null || query.isBlank() -> ""
        completion != null -> completion
        else -> "  → ${formatElementText(theme.drawer, topLabel)}"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(theme.background).copy(alpha = 0.90f))
            .systemBarsPadding()
            .imePadding()
            .padding(horizontal = 24.dp, vertical = 16.dp)
            .pointerInput(Unit) {
                var dragDown = 0f
                detectVerticalDragGestures(
                    onDragStart = { dragDown = 0f },
                    onVerticalDrag = { _, d -> dragDown += d },
                    onDragEnd = { if (dragDown > 130f) onClose(); dragDown = 0f },
                )
            },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        ) {
            Text("> ", style = drawerStyle.copy(color = accent))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(formatElementText(theme.drawer, "search"), style = drawerStyle.copy(color = dim))
                } else if (ghost.isNotEmpty()) {
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(color = Color.Transparent)) { append(query) }
                            withStyle(SpanStyle(color = dim)) { append(ghost) }
                        },
                        style = drawerStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = drawerStyle,
                    cursorBrush = SolidColor(accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(
                        onGo = {
                            when {
                                results.isNotEmpty() -> onLaunchApp(results.first())
                                links.isNotEmpty() -> onLaunchShortcut(links.first())
                                people.isNotEmpty() -> onOpenContact(people.first(), prefs.contactAction)
                                offerWeb -> openGoogleSearch()
                            }
                        },
                    ),
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                )
            }
            if (query.isNotEmpty()) {
                Text(
                    text = "clear",
                    style = drawerStyle.copy(color = dim),
                    modifier = Modifier.clickable { query = "" }.padding(horizontal = 8.dp),
                )
            }
        }

        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (frequent.isNotEmpty()) {
                item {
                    Text(
                        text = formatElementText(theme.drawer, "# frequent"),
                        style = drawerStyle.copy(color = dim),
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                items(frequent, key = { (target, _, _) ->
                    when (target) {
                        is DrawerTarget.App -> "freq_app_${target.entry.key}"
                        is DrawerTarget.Shortcut -> "freq_sc_${target.entry.key}"
                        is DrawerTarget.Contact -> "freq_ct_${target.entry.lookupKey}"
                    }
                }) { (target, label, _) ->
                    Text(
                        text = formatElementText(theme.drawer, label),
                        style = drawerStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = {
                                    when (target) {
                                        is DrawerTarget.App -> onLaunchApp(target.entry)
                                        is DrawerTarget.Shortcut -> onLaunchShortcut(target.entry)
                                        is DrawerTarget.Contact -> onOpenContact(target.entry, prefs.contactAction)
                                    }
                                },
                                onLongClick = { menuTarget = target },
                            )
                            .padding(vertical = 7.dp),
                    )
                }
                item {
                    Text(
                        text = formatElementText(theme.drawer, "# all"),
                        style = drawerStyle.copy(color = dim),
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                    )
                }
            }

            items(results, key = { it.key }) { app ->
                Box {
                    Text(
                        text = formatElementText(theme.drawer, appLabel(app)) + if (app.isWork) " [w]" else "",
                        style = drawerStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = { onLaunchApp(app) },
                                onLongClick = { menuTarget = DrawerTarget.App(app) },
                            )
                            .padding(vertical = 7.dp),
                    )
                    val isMenu = (menuTarget as? DrawerTarget.App)?.entry?.key == app.key
                    DropdownMenu(expanded = isMenu, onDismissRequest = { menuTarget = null }) {
                        if (app.key in prefs.pinned) {
                            DropdownMenuItem(text = { Text("remove from home") }, onClick = { onUnpinApp(app.key); menuTarget = null })
                        } else {
                            DropdownMenuItem(text = { Text("pin to home") }, onClick = {
                                if (!onPinApp(app.key)) onToast("no vertical space left on home")
                                menuTarget = null
                            })
                        }
                        DropdownMenuItem(text = { Text("rename") }, onClick = {
                            renamingApp = app
                            renameDraft = appLabel(app)
                            menuTarget = null
                        })
                        DropdownMenuItem(text = { Text("hide") }, onClick = { onHideApp(app.key); menuTarget = null })
                        DropdownMenuItem(text = { Text("app info") }, onClick = { onAppInfo(app); menuTarget = null })
                        DropdownMenuItem(text = { Text("uninstall") }, onClick = { onUninstallApp(app); menuTarget = null })
                    }
                }
            }

            if (links.isNotEmpty()) {
                item {
                    Text(
                        text = formatElementText(theme.drawer, "# shortcuts"),
                        style = drawerStyle.copy(color = dim),
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                    )
                }
                items(links, key = { "sc_${it.key}" }) { sc ->
                    Box {
                        Text(
                            text = formatElementText(theme.drawer, sc.label) + if (sc.isWork) " [w]" else "",
                            style = drawerStyle,
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = { onLaunchShortcut(sc) },
                                    onLongClick = { menuTarget = DrawerTarget.Shortcut(sc) },
                                )
                                .padding(vertical = 7.dp),
                        )
                        val isMenu = (menuTarget as? DrawerTarget.Shortcut)?.entry?.key == sc.key
                        DropdownMenu(expanded = isMenu, onDismissRequest = { menuTarget = null }) {
                            DropdownMenuItem(text = { Text("remove shortcut") }, onClick = { onRemoveShortcut(sc); menuTarget = null })
                        }
                    }
                }
            }

            if (people.isNotEmpty()) {
                item {
                    Text(
                        text = formatElementText(theme.drawer, "# contacts"),
                        style = drawerStyle.copy(color = dim),
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                    )
                }
                items(people, key = { "c_${it.lookupKey}" }) { contact ->
                    val alias = contactSearchables[contact.id]?.let { matchedAlias(it, q) }
                    Box {
                        Text(
                            text = formatElementText(theme.drawer, contact.name + if (alias != null) " · $alias" else ""),
                            style = drawerStyle,
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = { onOpenContact(contact, prefs.contactAction) },
                                    onLongClick = { menuTarget = DrawerTarget.Contact(contact) },
                                )
                                .padding(vertical = 7.dp),
                        )
                        val isMenu = (menuTarget as? DrawerTarget.Contact)?.entry?.lookupKey == contact.lookupKey
                        DropdownMenu(expanded = isMenu, onDismissRequest = { menuTarget = null }) {
                            DropdownMenuItem(text = { Text("open contact") }, onClick = { onOpenContact(contact, ContactAction.OPEN); menuTarget = null })
                            if (!contact.number.isNullOrBlank()) {
                                DropdownMenuItem(text = { Text("call") }, onClick = { onOpenContact(contact, ContactAction.CALL); menuTarget = null })
                                DropdownMenuItem(text = { Text("text") }, onClick = { onOpenContact(contact, ContactAction.TEXT); menuTarget = null })
                            }
                            DropdownMenuItem(text = { Text("hide from search") }, onClick = { onHideContact(contact.lookupKey); menuTarget = null })
                        }
                    }
                }
            }

            if (offerWeb) {
                item {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = formatElementText(theme.drawer, "search google for \"$trimmed\" ›"),
                        style = drawerStyle.copy(color = accent),
                        modifier = Modifier.fillMaxWidth().clickable { openGoogleSearch() }.padding(vertical = 8.dp),
                    )
                }
            }
        }
    }

    renamingApp?.let { target ->
        AlertDialog(
            onDismissRequest = { renamingApp = null },
            title = { Text("rename") },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    placeholder = { Text(target.label) },
                    singleLine = true,
                )
            },
            dismissButton = {
                TextButton(onClick = { onRenameApp(target.key, ""); renamingApp = null }) { Text("reset") }
            },
            confirmButton = {
                TextButton(onClick = { onRenameApp(target.key, renameDraft); renamingApp = null }) { Text("ok") }
            },
        )
    }
}
