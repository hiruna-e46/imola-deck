package io.github.hiruna_e46.imoladeck

import android.content.Context
import android.content.Intent
import android.provider.Settings
import io.github.hiruna_e46.imoladeck.diag.HealthLog
import io.github.hiruna_e46.imoladeck.ui.Glyphs

/** One of the unit's own pages, as a tile on Settings › Unit. */
enum class UnitPage(val title: String, val sub: String, val icon: String) {
    WIFI("Wi-Fi", "Networks", Glyphs.WIFI),
    BLUETOOTH("Bluetooth", "Pair or remove phones", Glyphs.BLUETOOTH),
    SOUND("Sound", "Equaliser, balance", Glyphs.SOUND),
    SCREEN("Screen", "Backlight, screen-off", Glyphs.DISPLAY),
    CAR("Car settings", "CAN box, steering keys", Glyphs.CAR),
    DATE("Date and time", "Clock and time zone", Glyphs.CLOCK),
    LANGUAGE("Language", "Unit language", Glyphs.GLOBE),
    APPS("Apps", "Installed apps", Glyphs.APPS),
}

/**
 * Finds the unit's page for each [UnitPage]. Android's public Settings actions come first where
 * one exists (each says "a matching Activity may not exist", so every one is checked); Sound and
 * Car settings go to the unit maker's own app, found the way All apps finds it. A page that can't
 * be opened on this unit gets no tile.
 */
object UnitPages {
    fun intent(context: Context, page: UnitPage, apps: List<AppEntry>, prefs: Prefs): Intent? = when (page) {
        UnitPage.WIFI -> settings(context, Settings.ACTION_WIFI_SETTINGS)

        UnitPage.BLUETOOTH -> settings(context, Settings.ACTION_BLUETOOTH_SETTINGS) ?: app(context, AppRepo.guess(apps, "bluetooth")?.pkg)

        UnitPage.SOUND -> app(context, AppRepo.guess(apps, "eq")?.pkg) ?: settings(context, Settings.ACTION_SOUND_SETTINGS)

        UnitPage.SCREEN -> settings(context, Settings.ACTION_DISPLAY_SETTINGS)

        UnitPage.CAR -> app(context, prefs.vehiclePkg.ifBlank { AppRepo.guess(apps, "vehicle")?.pkg.orEmpty() })

        UnitPage.DATE -> settings(context, Settings.ACTION_DATE_SETTINGS)

        UnitPage.LANGUAGE -> settings(context, Settings.ACTION_LOCALE_SETTINGS)

        UnitPage.APPS -> settings(
            context,
            Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS,
            Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS,
            Settings.ACTION_APPLICATION_SETTINGS,
        )
    }

    /** Opens the page; false if this unit has none or refused. */
    fun open(context: Context, page: UnitPage, apps: List<AppEntry>, prefs: Prefs): Boolean {
        val i = intent(context, page, apps, prefs) ?: return false
        return try {
            context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            HealthLog.add("UNIT", "Opened ${page.title}: ${describe(context, i)}")
            true
        } catch (e: Exception) {
            HealthLog.error("Unit page ${page.title}", e)
            false
        }
    }

    /** The screen an intent leads to, as package/class, for the Unit check. */
    fun describe(context: Context, i: Intent?): String {
        if (i == null) return "none on this unit"
        val c = i.component ?: try {
            i.resolveActivity(context.packageManager)
        } catch (_: Exception) {
            null
        }
        return c?.flattenToShortString() ?: "none on this unit"
    }

    private fun settings(context: Context, vararg actions: String): Intent? {
        for (a in actions) {
            val i = Intent(a)
            val found = try {
                i.resolveActivity(context.packageManager) != null
            } catch (_: Exception) {
                false
            }
            if (found) return i
        }
        return null
    }

    private fun app(context: Context, pkg: String?): Intent? {
        if (pkg.isNullOrBlank() || pkg == SELF_SETTINGS) return null
        return try {
            context.packageManager.getLaunchIntentForPackage(pkg)
        } catch (_: Exception) {
            null
        }
    }
}
