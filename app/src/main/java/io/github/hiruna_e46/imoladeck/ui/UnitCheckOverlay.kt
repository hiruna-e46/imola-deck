package io.github.hiruna_e46.imoladeck.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.hiruna_e46.imoladeck.AppEntry
import io.github.hiruna_e46.imoladeck.bar.BarService
import io.github.hiruna_e46.imoladeck.diag.Discover
import io.github.hiruna_e46.imoladeck.diag.UnitCheck
import io.github.hiruna_e46.imoladeck.ui.theme.Dims
import io.github.hiruna_e46.imoladeck.ui.theme.Palette
import io.github.hiruna_e46.imoladeck.ui.theme.TypeScale
import kotlinx.coroutines.delay

/** The name column of the read-out. TODO(WP4): needs a token (unit-check-label-w 210, Code-handoff rule 3). */
private val KEY_COL = 210.dp

/**
 * The Unit check screen (Settings › System › Diagnostics › Unit check). On the left, what Imola Deck
 * read from the unit; on the right, the apps the bar has seen, each with a key to keep the bar
 * away from it. It stays over every screen while open, like Discover, so it is still there after a
 * trip to another app. Its text keeps the 24 floor like every other screen: the keys scroll
 * sideways and both columns scroll down.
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
    val small = text(TypeScale.body, Palette.inkMuted)
    val body = text(TypeScale.body, Palette.inkText)
    val canSave = !UnitCheck.running && UnitCheck.groups.isNotEmpty()

    Box(Modifier.fillMaxSize().background(Palette.scrimTools).tapGuard().swallowTaps()) {
        TabbedPanel(
            "Unit check",
            Glyphs.CARD,
            primary = false,
            solid = true,
            modifier = Modifier.fillMaxSize().padding(horizontal = Dims.space8, vertical = Dims.space4),
            onTitleClick = onDismiss,
        ) {
            Column(
                Modifier.fillMaxSize().padding(horizontal = Dims.space14, vertical = Dims.space8),
                verticalArrangement = Arrangement.spacedBy(Dims.space6),
            ) {
                BasicText(
                    "Reads what the new features depend on. Nothing on the unit is changed and nothing leaves it. Save it and send the file with your report.",
                    style = small,
                )
                BasicText(UnitCheck.status, style = statusStyle(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                // The keys scroll sideways when they don't fit (Text size › Large); Close stays in reach.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(Dims.space10),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FlatKey(
                            if (UnitCheck.running) Glyphs.WAITING else Glyphs.REFRESH,
                            if (UnitCheck.running) "Reading…" else "Read again",
                            fit = FlatKeyFit.Diag,
                            enabled = !UnitCheck.running,
                        ) {
                            UnitCheck.run(ctx, apps, p)
                        }
                        FlatKey(Glyphs.CHECK, "Save on unit", fit = FlatKeyFit.Diag, enabled = canSave) { UnitCheck.saveOnUnit(ctx) }
                        FlatKey(Glyphs.FILES, "Save to USB…", fit = FlatKeyFit.Diag, enabled = canSave) {
                            try {
                                save.launch(UnitCheck.fileName())
                            } catch (_: Exception) {
                                UnitCheck.saveOnUnit(ctx)
                            }
                        }
                        FlatKey(Glyphs.CHEVRON, "Discover", fit = FlatKeyFit.Diag, trailing = true) { Discover.open = true }
                    }
                    FlatKey(Glyphs.CLOSE, "Close", Modifier.padding(start = Dims.space10), fit = FlatKeyFit.Diag, onClick = onDismiss)
                }
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dims.space18)) {
                    // A few hundred rows: only the ones on screen are built, so opening it does not stall the unit.
                    LazyColumn(Modifier.weight(1.35f).fillMaxHeight()) {
                        UnitCheck.groups.forEach { g ->
                            item { SectionHeading(g.title) }
                            items(g.rows) { (k, v) ->
                                Row(Modifier.padding(vertical = 1.dp), horizontalArrangement = Arrangement.spacedBy(Dims.space10)) {
                                    // The name wraps in its column rather than being cut.
                                    BasicText(k, style = small, modifier = Modifier.width(KEY_COL))
                                    BasicText(v, style = body, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                        SectionHeading("Where the menu bar shows")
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
                                modifier = Modifier.padding(top = Dims.space6),
                            )
                        }
                        seen.forEach { s ->
                            val mine = s.pkg in hidden
                            // Fixed by Imola Deck: its own screens, the cameras and the phone app.
                            val fixed = !mine && (s.pkg == ctx.packageName || BarService.alwaysHides(p, s.pkg))
                            val name = apps.firstOrNull { it.pkg == s.pkg }?.label ?: s.pkg.substringAfterLast('.')
                            Row(
                                Modifier.fillMaxWidth().padding(top = Dims.space6),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Dims.space10),
                            ) {
                                Column(Modifier.weight(1f)) {
                                    BasicText(name, style = body, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

                                    mine -> FlatKey(Glyphs.EYE, "Show bar here", fit = FlatKeyFit.Diag) {
                                        BarService.setHidden(p, s.pkg, false)
                                    }

                                    else -> FlatKey(Glyphs.EYE_OFF, "Hide bar here", fit = FlatKeyFit.Diag) {
                                        BarService.setHidden(p, s.pkg, true)
                                    }
                                }
                            }
                        }
                        SectionHeading("If the menu bar is off again after each drive")
                        BasicText(
                            "Some units close Imola Deck when the ignition goes off, and Android then switches the menu bar off. " +
                                "One step from a computer lets Imola Deck switch it back on by itself. With USB debugging on and the unit connected, type:",
                            style = small,
                        )
                        BasicText(
                            UnitCheck.grantCommand(ctx),
                            style = body.copy(color = Palette.inkStrong),
                            modifier = Modifier.padding(vertical = Dims.space6),
                        )
                        BasicText(
                            if (BarService.canSwitchItself(ctx)) {
                                "Done on this unit: Imola Deck may switch the menu bar back on."
                            } else {
                                "Not done on this unit. Only needed if the menu bar keeps going off."
                            },
                            style = small,
                        )
                        Spacer(Modifier.height(Dims.space12))
                    }
                }
            }
        }
    }
}

private fun statusStyle() = text(TypeScale.body, Palette.inkSec, FontWeight.Medium)
