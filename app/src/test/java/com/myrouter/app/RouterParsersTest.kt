package com.myrouter.app

import com.myrouter.app.data.model.AclMode
import com.myrouter.app.data.router.RouterParsers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouterParsersTest {

    @Test
    fun parseDeviceName_extractsKnownKeys() {
        assertEquals("HG6145D2", RouterParsers.parseDeviceName("""{"device_name":"HG6145D2"}"""))
        assertEquals("HG6145D2", RouterParsers.parseDeviceName("""{"ModelName":"HG6145D2"}"""))
        assertEquals("HG6145D2", RouterParsers.parseDeviceName("""{"data":{"ProductClass":"HG6145D2"}}"""))
        assertEquals("HG6145D2", RouterParsers.parseDeviceName("""{"unknown":"value"}""", fallback = "HG6145D2"))
    }

    @Test
    fun parseConnectedDevices_handlesNestedArraysAndMissingFields() {
        val raw = """
            {
              "data": {
                "wifi_clients": [
                  {
                    "HostName": "Galaxy-S24",
                    "MACAddress": "aa:bb:cc:dd:ee:01",
                    "IPAddress": "192.168.1.12",
                    "Band": "5G",
                    "RSSI": -48
                  },
                  {
                    "mac": "AA-BB-CC-DD-EE-02",
                    "ip": "192.168.1.25",
                    "ssid": "WE_Home_2.4G",
                    "signal": "-71 dBm"
                  }
                ]
              }
            }
        """.trimIndent()

        val devices = RouterParsers.parseConnectedDevices(raw)
        assertEquals(2, devices.size)

        assertEquals("AA:BB:CC:DD:EE:01", devices[0].mac)
        assertEquals("Galaxy-S24", devices[0].hostName)
        assertEquals("5 GHz", devices[0].band)
        assertEquals(-48, devices[0].rssi)

        assertEquals("AA:BB:CC:DD:EE:02", devices[1].mac)
        assertEquals("", devices[1].hostName)
        assertEquals("2.4 GHz", devices[1].band)
        assertEquals(-71, devices[1].rssi)
    }

    @Test
    fun parseConnectedDevices_handlesEmptyOrInvalidJsonSafely() {
        assertTrue(RouterParsers.parseConnectedDevices("").isEmpty())
        assertTrue(RouterParsers.parseConnectedDevices("{broken-json").isEmpty())
        assertTrue(RouterParsers.parseConnectedDevices("""{"status":"ok"}""").isEmpty())
    }

    @Test
    fun parseAclState_detectsBlacklistAndWhitelistModes() {
        val blacklistJson = """
            {
              "acl_enable": 1,
              "acl_mode": "deny",
              "mac_list": [
                {"mac": "11:22:33:44:55:66", "name": "Old TV"}
              ]
            }
        """.trimIndent()

        val blState = RouterParsers.parseAclState(blacklistJson)
        assertEquals(AclMode.BLACKLIST, blState.mode)
        assertTrue(blState.enabled)
        assertEquals(1, blState.blockedEntries.size)
        assertEquals("11:22:33:44:55:66", blState.blockedEntries[0].mac)
        assertEquals("Old TV", blState.blockedEntries[0].name)

        val whitelistJson = """{"policy":"allow","enable":true,"rules":[]}"""
        val wlState = RouterParsers.parseAclState(whitelistJson)
        assertEquals(AclMode.WHITELIST, wlState.mode)
        assertFalse(wlState.blockedEntries.isNotEmpty())
    }

    @Test
    fun normalizeMac_handlesColonsDashesAndLowercase() {
        assertEquals("AA:BB:CC:DD:EE:FF", RouterParsers.normalizeMac("aa-bb-cc-dd-ee-ff"))
        assertEquals("AA:BB:CC:DD:EE:FF", RouterParsers.normalizeMac("aabbccddeeff"))
        assertEquals("", RouterParsers.normalizeMac("not-a-mac"))
    }
}
