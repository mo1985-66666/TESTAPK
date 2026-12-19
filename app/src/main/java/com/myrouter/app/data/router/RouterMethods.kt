package com.myrouter.app.data.router

import com.myrouter.app.data.model.RouterMethodsConfig

/**
 * Single source of truth for Fiberhome HG6145D2 ajaxmethod names.
 * Replace "<<FILL>>" values directly, or use Settings -> Learn Mode in the app
 * to capture and override them without rebuilding.
 */
object RouterMethods {
    const val LOGIN = "do_login"
    const val DEVICE_NAME = "get_device_name"

    // TODO-FILL: connected Wi-Fi clients list
    const val WIFI_CLIENTS = "<<FILL>>"

    // TODO-FILL: read current Wi-Fi ACL (MAC filter) list + mode
    const val ACL_GET = "<<FILL>>"

    // TODO-FILL: add / delete an ACL entry
    const val ACL_SET = "<<FILL>>"

    fun resolveClients(overrides: RouterMethodsConfig): String =
        overrides.wifiClients.takeIf { it.isNotBlank() && it != "<<FILL>>" }
            ?: WIFI_CLIENTS.takeIf { it != "<<FILL>>" }.orEmpty()

    fun resolveAclGet(overrides: RouterMethodsConfig): String =
        overrides.aclGet.takeIf { it.isNotBlank() && it != "<<FILL>>" }
            ?: ACL_GET.takeIf { it != "<<FILL>>" }.orEmpty()

    fun resolveAclAdd(overrides: RouterMethodsConfig): String =
        overrides.aclAdd.takeIf { it.isNotBlank() && it != "<<FILL>>" }
            ?: ACL_SET.takeIf { it != "<<FILL>>" }.orEmpty()

    fun resolveAclDelete(overrides: RouterMethodsConfig): String =
        overrides.aclDelete.takeIf { it.isNotBlank() && it != "<<FILL>>" }
            ?: ACL_SET.takeIf { it != "<<FILL>>" }.orEmpty()
}
