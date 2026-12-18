package io.github.hiruna_e46.imoladeck

import io.github.hiruna_e46.imoladeck.diag.Redact
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** What must never reach a saved log, and what must stay readable in one. */
class RedactTest {
    @Before fun freshAliases() = Redact.reset()

    private fun hidden(line: String, address: String) {
        val out = Redact.text(line)
        assertFalse("$line -> $out", out.contains(address, ignoreCase = true))
        assertTrue("$line -> $out", out.contains("[device "))
    }

    @Test fun addressesWithColonsOrDashes() {
        hidden("connected to AA:BB:CC:DD:EE:FF", "AA:BB:CC:DD:EE:FF")
        hidden("connected to aa-bb-cc-dd-ee-ff now", "aa-bb-cc-dd-ee-ff")
    }

    @Test fun aLabelInFrontDoesNotShieldTheAddress() {
        hidden("mac:AA:BB:CC:DD:EE:FF", "AA:BB:CC:DD:EE:FF")
        hidden("addr=AA:BB:CC:DD:EE:FF", "AA:BB:CC:DD:EE:FF")
        hidden("bd:AA:BB:CC:DD:EE:0F", "AA:BB:CC:DD:EE:0F")
        assertEquals("mac:[device 1]", Redact.text("mac:AA:BB:CC:DD:EE:FF"))
    }

    @Test fun aColonAfterDoesNotShieldTheAddress() {
        hidden("AA:BB:CC:DD:EE:FF: connected", "AA:BB:CC:DD:EE:FF")
        hidden("device AA:BB:CC:DD:EE:FF, rssi -60", "AA:BB:CC:DD:EE:FF")
    }

    @Test fun addressesWithoutSeparators() {
        hidden("wlan0 aabbccddeeff up", "aabbccddeeff")
        hidden("peer AABB.CCDD.EEFF", "AABB.CCDD.EEFF")
        hidden("content://bt/AA%3ABB%3ACC%3ADD%3AEE%3AFF/cover", "AA%3ABB%3ACC%3ADD%3AEE%3AFF")
    }

    @Test fun anAddressStraightAfterAWordIsHidden() {
        hidden("addrAA:BB:CC:DD:EE:FF", "AA:BB:CC:DD:EE:FF")
        hidden("wlanaa-bb-cc-dd-ee-ff up", "aa-bb-cc-dd-ee-ff")
    }

    @Test fun theEndOfAUuidIsNotAnAddress() {
        val uuid = "0000110a-0000-1000-8000-00805f9b34fb"
        assertEquals("uuid $uuid", Redact.text("uuid $uuid"))
        hidden("wlan0-aabbccddeeff", "aabbccddeeff")
    }

    @Test fun aLabelOfTwoHexLettersGivesTheSameAlias() {
        assertEquals("[device 1] [device 1]", Redact.text("AA:BB:CC:DD:EE:0F bd:AA:BB:CC:DD:EE:0F"))
    }

    @Test fun oneAliasPerDeviceHoweverItIsWritten() {
        assertEquals("[device 1] [device 1] [device 1]", Redact.text("AA:BB:CC:DD:EE:FF aa-bb-cc-dd-ee-ff aabbccddeeff"))
        assertEquals("[device 1] [device 2]", Redact.text("AA:BB:CC:DD:EE:FF 11:22:33:44:55:6A"))
    }

    @Test fun longerHexRunsAreNotAddresses() {
        val fingerprint = "A4:0D:A8:0A:59:D1:70:CA:A9:50:CF:15:C1:8C:45:4D:47:A3:9B:26"
        assertEquals("cert $fingerprint", Redact.text("cert $fingerprint"))
        assertEquals("id 0123456789abcdef0123", Redact.text("id 0123456789abcdef0123"))
        assertEquals("fe80::1a2b:3c4d:5e6f:7a8b", Redact.text("fe80::1a2b:3c4d:5e6f:7a8b"))
    }

    @Test fun datesAndBuildNumbersStay() {
        assertEquals("built 202409070428", Redact.text("built 202409070428"))
        assertEquals("UJC201-V1.1.04R1-240907_0428", Redact.text("UJC201-V1.1.04R1-240907_0428"))
        assertEquals("at 12:34:56", Redact.text("at 12:34:56"))
        assertEquals("version 2024.0907.0428", Redact.text("version 2024.0907.0428"))
    }

    @Test fun learnedValuesAreHiddenWherever() {
        Redact.learn("SN12345678", "abc")
        assertEquals("serial [hidden] ok abc", Redact.text("serial SN12345678 ok abc"))
    }

    @Test fun keysThatAlwaysHoldSomethingPrivate() {
        val secret = listOf(
            "ro.serialno", "android_id", "persist.sys.wifi.mac", "ro.boot.wifimac", "persist.bluetooth.btaddr",
            "bluetooth_address", "bluetooth_name", "device_name", "wifi_ap_ssid", "wifi_ap_password", "wifi_psk",
            "ro.boot.mac.eth", "persist.vendor.deviceid", "wifi_p2p_device_name",
        )
        for (k in secret) {
            assertTrue(k, Redact.isSecretKey(k))
            assertEquals(k, Redact.HIDDEN, Redact.value(k, "anything"))
        }
    }

    @Test fun identifiersAreLearnedButNamesAreNot() {
        Redact.learnFrom(mapOf("ro.serialno" to "SN12345678", "wifi_ap_password" to "hunter2hunter2", "device_name" to "AC8257"))
        assertEquals("[hidden] [hidden] AC8257", Redact.text("SN12345678 hunter2hunter2 AC8257"))
    }

    @Test fun keysWorthReadingStayReadable() {
        val plain = listOf(
            "ro.product.name", "ro.build.display.id", "ro.build.type", "persist.jancar.right.drive", "screen_brightness",
            "phoneMode", "wifi_on", "bluetooth_on", "ro.product.machine", "sys.jancar.ccd",
        )
        for (k in plain) assertFalse(k, Redact.isSecretKey(k))
    }

    @Test fun everySecretKeyIsAlsoRisky() {
        for (k in listOf("ro.serialno", "bluetooth_name", "wifi_ap_password", "persist.sys.wifi.mac")) assertTrue(k, Redact.isRiskyKey(k))
        assertTrue(Redact.isRiskyKey("persist.jancar.licence"))
        assertTrue(Redact.isRiskyKey("ro.jancar.sn"))
        assertFalse(Redact.isRiskyKey("persist.jancar.right.drive"))
    }
}
