package de.dailydose.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import de.dailydose.R
import de.dailydose.data.Settings
import de.dailydose.viewmodel.DoseViewModel

private enum class Tab(val route: String, val title: String, val icon: ImageVector) {
    TODAY("today", "Heute", Icons.Default.Home),
    PREPARATIONS("preparations", "Präparate", Icons.AutoMirrored.Filled.List),
    HISTORY("history", "Verlauf", Icons.Default.DateRange),
    SETTINGS("settings", "Einstellungen", Icons.Default.Settings)
}

private const val NEW = "new"
private const val PREPARATION = "preparation"
private const val REMINDER = "reminder"

@Composable
fun DailyDoseRoot(model: DoseViewModel, settings: Settings?) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination
    val tab = Tab.entries.firstOrNull { it.matches(current) }
    val snapshot by model.snapshots.collectAsStateWithLifecycle()
    val day by model.today.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val showToday by model.showToday.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val addPreparation = { nav.navigate("$PREPARATION/$NEW") { launchSingleTop = true } }

    LaunchedEffect(model) {
        model.messages.collect { snackbar.showSnackbar(it, withDismissAction = true) }
    }
    LaunchedEffect(showToday) {
        if (showToday) {
            nav.switchTab(Tab.TODAY)
            model.showToday.value = false
        }
    }

    val introductory = settings?.introduced == false && (tab == Tab.TODAY || current == null)
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 18.dp)
                .heightIn(min = 58.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                if (tab == null && current != null) {
                    IconButton(onClick = { nav.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück")
                    }
                } else {
                    Image(painterResource(R.drawable.ic_app), null, Modifier.size(31.dp))
                }
                Text("DailyDose", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground)
            }
        },
        bottomBar = {
            if (tab != null && !introductory) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                    Tab.entries.forEach { target ->
                        NavigationBarItem(selected = target == tab, onClick = {
                            if (target != tab) nav.switchTab(target)
                        }, icon = { Icon(target.icon, null) },
                            label = { Text(target.title, maxLines = 2, style = MaterialTheme.typography.labelSmall) })
                    }
                }
            }
        },
        floatingActionButton = {
            if (tab == Tab.PREPARATIONS && snapshot != null) {
                FloatingActionButton(onClick = addPreparation,
                    containerColor = MaterialTheme.colorScheme.primaryContainer) {
                    Icon(Icons.Default.Add, contentDescription = "Neues Präparat")
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { insets ->
        NavHost(
            nav,
            startDestination = Tab.TODAY.route,
            modifier = Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets).imePadding(),
            enterTransition = { fadeIn(tween(180)) },
            exitTransition = { fadeOut(tween(130)) }
        ) {
            composable(Tab.TODAY.route) {
                val data = snapshot
                when {
                    data == null || settings == null -> Loading()
                    else -> Page {
                        AnimatedContent(settings.introduced, label = "Startseite") { introduced ->
                            if (introduced) {
                                TodayScreen(data, day, addPreparation) { item, taken -> model.document(item, day, taken) }
                            } else {
                                Introduction({
                                    model.finishIntro()
                                    addPreparation()
                                }, model::finishIntro)
                            }
                        }
                    }
                }
            }
            composable(Tab.PREPARATIONS.route) {
                val data = snapshot
                if (data == null) Loading() else Page(extraBottom = true) {
                    PreparationsScreen(data, { nav.navigate("$PREPARATION/$it") { launchSingleTop = true } }, addPreparation)
                }
            }
            composable(Tab.HISTORY.route) {
                val data = snapshot
                if (data == null) Loading() else Page { HistoryScreen(data, day, model::document) }
            }
            composable(Tab.SETTINGS.route) {
                val data = snapshot
                if (data == null || settings == null) Loading() else Page {
                    SettingsScreen(settings, data, model,
                        { nav.navigate("$REMINDER/$NEW") { launchSingleTop = true } },
                        { nav.navigate("$REMINDER/$it") { launchSingleTop = true } },
                        { nav.navigate("$PREPARATION/$it") { launchSingleTop = true } })
                }
            }
            composable("$PREPARATION/{id}") { back ->
                val id = back.arguments?.getString("id")
                val data = snapshot
                val original = data?.preparations?.find { it.id == id }
                when {
                    data == null -> Loading()
                    original == null && id != NEW -> Page {
                        EmptyPanel("Präparat nicht verfügbar", "Es wurde inzwischen entfernt.")
                    }
                    else -> Page {
                        PreparationEditor(original, original?.let { data.slots(it.id) }.orEmpty(), busy,
                            { prep, slots -> model.save(prep, slots) { nav.finishEditing(back) } },
                            { archived -> original?.let { model.archive(it.id, archived) } })
                    }
                }
            }
            composable("$REMINDER/{id}") { back ->
                val id = back.arguments?.getString("id")
                val data = snapshot
                val original = data?.reminders?.find { it.id == id }
                when {
                    data == null -> Loading()
                    original == null && id != NEW -> Page {
                        EmptyPanel("Erinnerung nicht verfügbar", "Sie wurde inzwischen entfernt.")
                    }
                    else -> Page {
                        ReminderEditor(original, busy, {
                            model.saveReminder(it) { nav.finishEditing(back) }
                        }, {
                            original?.let { model.removeReminder(it.id) { nav.finishEditing(back) } }
                        })
                    }
                }
            }
        }
    }
}

private fun Tab.matches(destination: NavDestination?): Boolean =
    destination?.hierarchy?.any { it.route == route } == true

private fun NavHostController.switchTab(tab: Tab) {
    navigate(tab.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private fun NavHostController.finishEditing(entry: NavBackStackEntry) {
    if (currentBackStackEntry == entry) popBackStack()
}

@Composable
private fun Page(extraBottom: Boolean = false, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 650.dp).fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = if (extraBottom) 91.dp else 26.dp)) {
            content()
        }
    }
}

@Composable
private fun Loading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
private fun Introduction(add: () -> Unit, skip: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(19.dp)) {
        Heading("Willkommen bei DailyDose", "Deine tägliche Übersicht für Medikamente und Supplements.")
        Panel(color = MaterialTheme.colorScheme.primaryContainer) {
            listOf(
                "Präparate hinzufügen" to "Lege deine Präparate und die geplanten Einnahmezeiten fest.",
                "Einnahmen abhaken" to "Dokumentiere jede Einnahme mit einem Tippen.",
                "Erinnerungen einstellen" to "Lass dich auf Wunsch an geplante Einnahmen erinnern."
            ).forEachIndexed { index, (title, body) ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(body, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Button(onClick = add, modifier = Modifier.fillMaxWidth()) { Text("Erstes Präparat anlegen") }
        TextButton(onClick = skip, modifier = Modifier.fillMaxWidth()) { Text("Übersicht öffnen") }
    }
}
