package com.mgm.adbtools.command

import com.android.ddmlib.IDevice
import com.mgm.adbtools.DUMPSYS_ACTIVITY
import com.mgm.adbtools.ShellOutputReceiver
import com.mgm.adbtools.executeShellCommandWithTimeout

object FirebaseCommand {
    private const val DEBUG_PROPERTY = "debug.firebase.analytics.app"
    private const val NO_DEBUG_APP = ".none."
    private val packageName = Regex("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)*")

    private val resumedActivity = Regex(
        """\b(topResumedActivity|mResumedActivity):\s*ActivityRecord\{[^\s]+\s+u([0-9]+)\s+([^/\s]+)/"""
    )

    data class ForegroundApp(val packageName: String, val userId: Int)

    fun getForegroundApp(device: IDevice): ForegroundApp? =
        parseForegroundApp(shell(device, "$DUMPSYS_ACTIVITY activities | grep -E 'topResumedActivity|mResumedActivity'"))

    internal fun parseForegroundApp(output: String): ForegroundApp? {
        val activities = resumedActivity.findAll(output).toList()
        val focused = activities.filter { it.groupValues[1] == "topResumedActivity" }.ifEmpty { activities }
        return focused.mapNotNull { activity ->
            val app = activity.groupValues[3]
            val userId = activity.groupValues[2].toIntOrNull()
            if (userId != null && packageName.matches(app)) ForegroundApp(app, userId) else null
        }.distinct().singleOrNull()
    }

    fun getDebugApp(device: IDevice): String? {
        val value = readProperty(device, DEBUG_PROPERTY)
        if (value.isEmpty() || value == NO_DEBUG_APP) return null
        check(packageName.matches(value)) { "Unexpected Firebase DebugView property: $value" }
        return value
    }

    fun setDebugApp(device: IDevice, app: String?, expectedDebugApp: String?, userId: Int? = null): String? {
        require(app == null || packageName.matches(app)) { "Invalid Android package name: $app" }
        check(getDebugApp(device) == expectedDebugApp) { "DebugView changed on the device. Refresh and try again." }
        if (app != null) {
            val userOption = userId?.let { "--user $it " }.orEmpty()
            check(shell(device, "pm path $userOption'$app'").lineSequence().any { it.startsWith("package:") }) {
                "$app is not installed on the selected device."
            }
        }
        writeProperty(device, DEBUG_PROPERTY, app ?: NO_DEBUG_APP)
        if (app != null) {
            writeProperty(device, "log.tag.FA", "VERBOSE")
            writeProperty(device, "log.tag.FA-SVC", "VERBOSE")
        }
        return getDebugApp(device).also {
            check(it == app) { "The device did not apply the requested DebugView setting." }
        }
    }

    private fun readProperty(device: IDevice, property: String): String =
        shell(device, "getprop $property").trim()

    private fun writeProperty(device: IDevice, property: String, value: String) {
        val output = shell(device, "setprop $property '$value'")
        check(output.isBlank()) { output }
    }

    private fun shell(device: IDevice, command: String): String {
        val receiver = ShellOutputReceiver()
        device.executeShellCommandWithTimeout(command, receiver)
        return receiver.toString()
    }
}
