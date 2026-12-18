package io.github.hiruna_e46.imoladeck

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import io.github.hiruna_e46.imoladeck.diag.HealthLog

/**
 * Wi-Fi, Bluetooth and hotspot as Quick controls and the bar show them.
 *
 * Everything here is read from what Android hands to any app, with no network permission:
 * - Wi-Fi on or off: Settings.Global "wifi_on" and the sticky Wi-Fi state broadcast.
 * - Wi-Fi connected: the sticky network state broadcast. The network's name is not read (Android 9
 *   gives it only with location permission and Location on).
 * - Hotspot: the sticky access-point and tethering broadcasts. Android has no public way to read
 *   or switch a hotspot on API 28, so this is best effort and status only.
 * - Bluetooth: the adapter's state, and the name of a phone that connects while Imola Deck runs.
 *
 * Switching needs CHANGE_WIFI_STATE and BLUETOOTH_ADMIN. Neither lets the app use the network.
 * A value stays null until the unit has said something, and the tiles then offer the unit's own
 * page instead of a switch.
 */
// The only context kept here is the application context, which lives as long as the process does.
@SuppressLint("StaticFieldLeak")
object Radios {
    var wifiOn by mutableStateOf<Boolean?>(null)
        private set
    var wifiConnected by mutableStateOf(false)
        private set
    var bluetoothOn by mutableStateOf<Boolean?>(null)
        private set

    /** The phone connected over Bluetooth, if Android has named one since Imola Deck started. */
    var bluetoothDevice by mutableStateOf<String?>(null)
        private set
    var hotspotOn by mutableStateOf<Boolean?>(null)
        private set

    private const val WIFI_STATE = "android.net.wifi.WIFI_STATE_CHANGED"
    private const val WIFI_NETWORK = "android.net.wifi.STATE_CHANGE"
    private const val AP_STATE = "android.net.wifi.WIFI_AP_STATE_CHANGED"
    private const val TETHER_STATE = "android.net.conn.TETHER_STATE_CHANGED"

    private val main = Handler(Looper.getMainLooper())
    private var started = false

    private lateinit var app: Context

    /** True once the access-point broadcast has been seen: it is trusted over the tethering one. */
    private var apSeen = false

    /** The connected phone's address, to tell its disconnect from another device's. Never logged or shown. */
    private var deviceAddress: String? = null

    /** What each source last said, for the Unit check. Main thread only. */
    private val seen = LinkedHashMap<String, String>()

    fun start(context: Context) {
        if (started) return
        started = true
        app = context.applicationContext
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                try {
                    onBroadcast(i)
                } catch (e: Exception) {
                    HealthLog.error("Radios: ${i.action}", e)
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(WIFI_STATE)
            addAction(WIFI_NETWORK)
            addAction(AP_STATE)
            addAction(TETHER_STATE)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        try {
            // The sticky ones (Wi-Fi, access point, tethering) arrive straight away with the current state.
            ContextCompat.registerReceiver(app, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        } catch (e: Exception) {
            HealthLog.error("Radios: receiver", e)
        }
        try {
            app.contentResolver.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.WIFI_ON),
                false,
                object : ContentObserver(main) {
                    override fun onChange(selfChange: Boolean) = readWifiSetting()
                },
            )
        } catch (e: Exception) {
            HealthLog.error("Radios: wifi_on", e)
        }
        readWifiSetting()
        readBluetooth()
    }

    private fun readWifiSetting() {
        val v = try {
            Settings.Global.getInt(app.contentResolver, Settings.Global.WIFI_ON, -1)
        } catch (_: Exception) {
            -1
        }
        seen["Settings.Global wifi_on"] = if (v < 0) "not readable" else v.toString()
        if (v < 0) return
        // 0 off, 1 on, 2 on although aeroplane mode is on, 3 off because of aeroplane mode.
        val on = v == 1 || v == 2
        wifiOn = on
        if (!on) wifiConnected = false
    }

    private fun onBroadcast(i: Intent) {
        when (i.action) {
            WIFI_STATE -> {
                // WifiManager.WIFI_STATE_ENABLED is 3, WIFI_STATE_DISABLED is 1.
                val s = i.getIntExtra(WifiManager.EXTRA_WIFI_STATE, -1)
                seen["Wi-Fi state broadcast"] = s.toString()
                if (s == WifiManager.WIFI_STATE_ENABLED) wifiOn = true
                if (s == WifiManager.WIFI_STATE_DISABLED) {
                    wifiOn = false
                    wifiConnected = false
                }
            }

            WIFI_NETWORK -> {
                @Suppress("DEPRECATION")
                val info = i.getParcelableExtra<android.net.NetworkInfo>(WifiManager.EXTRA_NETWORK_INFO)

                @Suppress("DEPRECATION")
                val connected = info?.isConnected == true
                seen["Wi-Fi network broadcast"] = if (info == null) {
                    "no network info"
                } else if (connected) {
                    "connected"
                } else {
                    "not connected"
                }
                wifiConnected = connected
            }

            AP_STATE -> {
                // Hidden constants in Android 9: 13 is enabled, 11 is disabled, 14 is failed.
                val s = i.getIntExtra("wifi_state", -1)
                seen["Access point broadcast"] = s.toString()
                if (s == 13) {
                    apSeen = true
                    hotspotOn = true
                } else if (s == 11 || s == 14) {
                    apSeen = true
                    hotspotOn = false
                }
            }

            TETHER_STATE -> {
                val tethered = i.getStringArrayListExtra("tetherArray").orEmpty()
                val localOnly = i.getStringArrayListExtra("localOnlyArray").orEmpty()
                seen["Tethering broadcast"] = "tethered=${tethered.size} localOnly=${localOnly.size}"
                if (!apSeen) hotspotOn = tethered.isNotEmpty() || localOnly.isNotEmpty()
            }

            BluetoothAdapter.ACTION_STATE_CHANGED -> {
                val s = i.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)
                seen["Bluetooth state broadcast"] = s.toString()
                if (s == BluetoothAdapter.STATE_ON) bluetoothOn = true
                if (s == BluetoothAdapter.STATE_OFF) {
                    bluetoothOn = false
                    bluetoothDevice = null
                    deviceAddress = null
                }
            }

            BluetoothDevice.ACTION_ACL_CONNECTED -> {
                seen["Bluetooth connect broadcast"] = "seen"
                device(i)?.let { d ->
                    val name = nameOf(d)
                    if (name != null) {
                        bluetoothDevice = name
                        deviceAddress = d.address
                    }
                }
            }

            BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                seen["Bluetooth disconnect broadcast"] = "seen"
                val d = device(i)
                if (d == null || d.address == deviceAddress) {
                    bluetoothDevice = null
                    deviceAddress = null
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun device(i: Intent): BluetoothDevice? = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)

    @SuppressLint("MissingPermission")
    private fun nameOf(d: BluetoothDevice): String? = try {
        d.name?.trim()?.takeIf { it.isNotEmpty() && it.length <= 40 }
    } catch (_: Exception) {
        null
    }

    private fun adapter(): BluetoothAdapter? = try {
        app.getSystemService(BluetoothManager::class.java)?.adapter
    } catch (_: Exception) {
        null
    }

    /** Bluetooth as it is now, and a phone that was already connected before Imola Deck started, if Android says. */
    @SuppressLint("MissingPermission")
    private fun readBluetooth() {
        val a = adapter()
        if (a == null) {
            seen["Bluetooth adapter"] = "none"
            return
        }
        try {
            bluetoothOn = a.isEnabled
            seen["Bluetooth adapter"] = if (a.isEnabled) "on" else "off"
        } catch (e: Exception) {
            seen["Bluetooth adapter"] = "not readable (${e.javaClass.simpleName})"
            return
        }
        if (bluetoothOn != true) return
        try {
            // isConnected is not in the public API; where Android refuses it, there is just no name yet.
            val isConnected = BluetoothDevice::class.java.getMethod("isConnected")
            val d = a.bondedDevices.orEmpty().firstOrNull { isConnected.invoke(it) == true }
            seen["Bluetooth connected at start"] = if (d != null) "a paired phone" else "none"
            if (d != null) {
                nameOf(d)?.let {
                    bluetoothDevice = it
                    deviceAddress = d.address
                }
            }
        } catch (e: Throwable) {
            seen["Bluetooth connected at start"] = "not readable (${e.javaClass.simpleName})"
        }
    }

    /**
     * Asks Android to switch Wi-Fi. False when it refuses: Android 9 does while a hotspot is on
     * (only its own Settings may switch then), and Android 10 and later always do. The caller then
     * opens the unit's Wi-Fi page.
     */
    @Suppress("DEPRECATION")
    fun setWifi(on: Boolean): Boolean {
        val ok = try {
            val wm = app.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            wm?.setWifiEnabled(on) == true
        } catch (e: Exception) {
            HealthLog.error("Quick controls: Wi-Fi", e)
            false
        }
        HealthLog.add("QUICK", "Wi-Fi ${if (on) "on" else "off"} asked: " + if (ok) "accepted" else "refused")
        return ok
    }

    /** Asks Android to switch Bluetooth. False when it refuses (Android 12 and later need a permission Imola Deck doesn't ask for). */
    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun setBluetooth(on: Boolean): Boolean {
        val ok = try {
            val a = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) null else adapter()
            when {
                a == null -> false
                on -> a.enable()
                else -> a.disable()
            }
        } catch (e: Exception) {
            HealthLog.error("Quick controls: Bluetooth", e)
            false
        }
        HealthLog.add("QUICK", "Bluetooth ${if (on) "on" else "off"} asked: " + if (ok) "accepted" else "refused")
        return ok
    }

    /** For the Unit check: what each source last said. No names or addresses. */
    fun facts(): List<Pair<String, String>> = buildList {
        add(
            "Wi-Fi" to when (wifiOn) {
                true -> if (wifiConnected) "on, connected" else "on"
                false -> "off"
                null -> "unknown"
            },
        )
        add(
            "Bluetooth" to
                when (bluetoothOn) {
                    true -> if (bluetoothDevice !=
                        null
                    ) {
                        "on, a phone is named"
                    } else {
                        "on, no phone named"
                    }

                    false -> "off"

                    null -> "unknown"
                },
        )
        add(
            "Hotspot" to when (hotspotOn) {
                true -> "on"
                false -> "off"
                null -> "unknown"
            },
        )
        seen.forEach { (k, v) -> add(k to v) }
    }
}
