package io.github.hiruna_e46.imoladeck.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.hiruna_e46.imoladeck.AppEntry
import io.github.hiruna_e46.imoladeck.bar.BarService
import io.github.hiruna_e46.imoladeck.diag.Discover
import io.github.hiruna_e46.imoladeck.diag.UnitCheck
import kotlinx.coroutines.delay

/**
 * The Unit check screen (Settings › System › Diagnostics › Unit check). On the left, what Imola Deck
 * read from the unit; on the right, the apps the bar has seen, each with a key to keep the bar
 * away from it. It stays over every screen while open, like Discover, so it is still there after a
 * trip to another app. A test tool for when the car is parked: its text is small on purpose, to
 * fit a screenshot.
 */
@Composable
fun UnitCheckOverlay(apps: List<AppEntry>, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val p = LocalPrefs.current
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) UnitCheck.saveTo(ctx, uri)
    }
    BackHandler(onBack = onDismiss)
    LaunchedEffect(Unit) { UnitCheck.run(ctx, apps, p) }
    // The list of apps the bar has seen grows while this is open (after a trip to another app).
    var seen by remember { mutableStateOf(BarService.recentApps()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2_000)
            seen = BarService.recentApps()
        }
    }
    val hidden = BarService.hideList(p)
    val small = ts(15, color = Ink.muted).copy(lineHeight = 19.sp)
    val body = ts(16, color = Ink.text).copy(lineHeight = 20.sp)
    val canSave = !UnitCheck.running && UnitCheck.groups.isNotEmpty()

    Box(Modifier.fillMaxSize().background(Color(0xF2000000)).tapGuard().swallowTaps()) {
        TabbedPanel(
            "Unit check",
            Glyphs.CARD,
            primary = false,
            solid = true,
            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp),
            onTitleClick = onDismiss,
        ) {
            Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BasicText(
                    "Reads what the new features depend on. Nothing on the unit is changed and nothing leaves it. Save it and send the file with your report.",
                    style = small,
                    maxLines = 2,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    DiagButton(if (UnitCheck.running) "Reading…" else "Read again", enabled = !UnitCheck.running) {
                        UnitCheck.run(ctx, apps, p)
                    }
                    DiagButton("Save on unit", enabled = canSave) { UnitCheck.saveOnUnit(ctx) }
                    DiagButton("Save to USB…", enabled = canSave) {
                        try {
                            save.launch(UnitCheck.fileName())
                        } catch (_: Exception) {
                            UnitCheck.saveOnUnit(ctx)
                        }
                    }
                    DiagButton("Discover") { Discover.open = true }
                    BasicText(
                        UnitCheck.status,
                        style = ts(15, FontWeight.Medium, Ink.sec),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    DiagButton("Close", onClick = onDismiss)
                }
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    // A few hundred rows: only the ones on screen are built, so opening it does not stall the unit.
                    LazyColumn(Modifier.weight(1.35f).fillMaxHeight()) {
                        UnitCheck.groups.forEach { g ->
                            item { CheckHeading(g.title) }
                            items(g.rows) { (k, v) ->
                                Row(Modifier.padding(vertical = 1.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    BasicText(k, style = small, modifier = Modifier.width(210.dp))
                                    BasicText(v, style = body, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                        CheckHeading("Where the menu bar shows")
                        BasicText(
                            "Every window the menu bar has been told about, newest first. If the menu bar gets in the way anywhere, " +
                                "hide it there. It hides for the phone app and for the two camera apps it knows by name. " +
                                "Whether one of them draws the camera on this unit is not known yet: with the car parked, " +
                                "select reverse, then find the new line here.",
                            style = small,
                        )
                        if (seen.isEmpty()) {
                            BasicText(
                                "None yet. Switch the menu bar on, open a few apps, and come back.",
                                style = body,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                        seen.forEach { s ->
                            val mine = s.pkg in hidden
                            // Fixed by Imola Deck: its own screens, the cameras and the phone app.
                            val fixed = !mine && (s.pkg == ctx.packageName || BarService.alwaysHides(p, s.pkg))
                            Row(
                                Modifier.fillMaxWidth().padding(top = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(Modifier.weight(1f)) {
                                    BasicText(
                                        apps.firstOrNull {
                                            it.pkg == s.pkg
                                        }?.label ?: s.pkg.substringAfterLast('.'),
                                        style = body,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    BasicText(s.pkg, style = small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    BasicText(
                                        if (s.screen) "A screen" else "Another window (a pop-up, a panel, or a picture over other apps)",
                                        style = small,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                when {
                                    fixed -> BasicText("Always hidden", style = small)
                                    mine -> DiagButton("Show bar here") { BarService.setHidden(p, s.pkg, false) }
                                    else -> DiagButton("Hide bar here") { BarService.setHidden(p, s.pkg, true) }
                                }
                            }
                        }
                        CheckHeading("If the menu bar is off again after each drive")
                        BasicText(
                            "Some units close Imola Deck when the ignition goes off, and Android then switches the menu bar off. " +
                                "One step from a computer lets Imola Deck switch it back on by itself. With USB debugging on and the unit connected, type:",
                            style = small,
                        )
                        BasicText(
                            UnitCheck.grantCommand(ctx),
                            style = body.copy(color = Ink.strong),
                            modifier = Modifier.padding(vertical = 6.dp),
                        )
                        BasicText(
                            if (BarService.canSwitchItself(ctx)) {
                                "Done on this unit: Imola Deck may switch the menu bar back on."
                            } else {
                                "Not done on this unit. Only needed if the menu bar keeps going off."
                            },
                            style = small,
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckHeading(title: String) {
    BasicText(title.uppercase(), style = ts(14, FontWeight.Medium, Ink.muted), modifier = Modifier.padding(top = 10.dp, bottom = 3.dp))
}
