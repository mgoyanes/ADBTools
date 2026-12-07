package com.mgm.adbtools.command

import com.android.ddmlib.IDevice
import com.mgm.adbtools.ShellOutputReceiver
import com.mgm.adbtools.executeShellCommandWithTimeout

object FirebaseCommand {
    private const val DEBUG_PROPERTY = "debug.firebase.analytics.app"
    private const val NO_DEBUG_APP = ".none."
    private val packageName = Regex("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)*")

    fun getDebugApp(device: IDevice): String? {
        val value = readProperty(device, DEBUG_PROPERTY)
        if (value.isEmpty() || value == NO_DEBUG_APP) return null
        check(packageName.matches(value)) { "Unexpected Firebase DebugView property: $value" }
        return value
    }

    fun setDebugApp(device: IDevice, app: String?, expectedDebugApp: String?): String? {
        require(app == null || packageName.matches(app)) { "Invalid Android package name: $app" }
        check(getDebugApp(device) == expectedDebugApp) { "DebugView changed on the device. Refresh and try again." }
        writeProperty(device, DEBUG_PROPERTY, app ?: NO_DEBUG_APP)
        if (app != null) {
            writeProperty(device, "log.tag.FA", "VERBOSE")
            writeProperty(device, "log.tag.FA-SVC", "VERBOSE")
        }
        return getDebugApp(device).also {
            check(it == app) { "The device did not apply the requested DebugView setting." }
        }
    }

    private fun readProperty(device: IDevice, property: String): String {
        val receiver = ShellOutputReceiver()
        device.executeShellCommandWithTimeout("getprop $property", receiver)
        return receiver.toString().trim()
    }

    private fun writeProperty(device: IDevice, property: String, value: String) {
        val receiver = ShellOutputReceiver()
        device.executeShellCommandWithTimeout("setprop $property '$value'", receiver)
        check(receiver.toString().isBlank()) { receiver.toString() }
    }
}
