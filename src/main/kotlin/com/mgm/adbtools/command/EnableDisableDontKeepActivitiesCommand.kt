package com.mgm.adbtools.command

import com.android.ddmlib.IDevice
import com.mgm.adbtools.ShellOutputReceiver
import com.mgm.adbtools.areDontKeepActivitiesEnabled
import com.mgm.adbtools.dumpUiHierarchy
import com.mgm.adbtools.executeShellCommandWithTimeout
import com.mgm.adbtools.pressBack

class EnableDisableDontKeepActivitiesCommand : NoInputCommand<String> {

    companion object {
        private const val SETTING_TITLE = "Don't keep activities"
        private const val MAX_SCROLL_ATTEMPTS = 20
        private val NODE_REGEX = Regex("""<node\b[^>]*>""")
        private val TEXT_ATTR_REGEX = Regex("""text="([^"]*)"""")
        private val BOUNDS_ATTR_REGEX = Regex("""bounds="\[(\d+),(\d+)]\[(\d+),(\d+)]"""")
    }

    override fun execute(device: IDevice): String {
        val originalState = device.areDontKeepActivitiesEnabled()
        val receiver = ShellOutputReceiver()
        device.executeShellCommandWithTimeout(
            "am start -W -a com.android.settings.APPLICATION_DEVELOPMENT_SETTINGS " +
                "--es :settings:fragment_args_key immediately_destroy_activities",
            receiver
        )
        check(receiver.toString().contains("Status: ok")) { "Could not open Developer options" }

        val initialPage = device.dumpUiHierarchy()
        check("""package="com.android.settings"""" in initialPage) {
            "Developer options are not visible. Unlock the device and try again."
        }
        val state = try {
            val target = locateSetting(device, initialPage)
                ?: error("Could not find \"$SETTING_TITLE\" in Developer options")
            toggleSetting(device, target, originalState)
        } finally {
            device.pressBack()
        }

        return when (state) {
            DontKeepActivitiesState.ENABLED -> "Enabled \"$SETTING_TITLE\""
            DontKeepActivitiesState.DISABLED -> "Disabled \"$SETTING_TITLE\""
        }
    }

    private fun toggleSetting(device: IDevice, target: Bounds, original: DontKeepActivitiesState): DontKeepActivitiesState {
        device.executeShellCommandWithTimeout("input tap ${target.centerX} ${target.centerY}", ShellOutputReceiver())
        repeat(10) {
            val state = device.areDontKeepActivitiesEnabled()
            if (state != original) return state
            Thread.sleep(200)
        }
        error("\"$SETTING_TITLE\" did not change on the device")
    }

    private fun locateSetting(device: IDevice, initialPage: String): Bounds? {
        var page = initialPage
        var forward = true
        repeat(MAX_SCROLL_ATTEMPTS) {
            val nodes = NODE_REGEX.findAll(page).map { it.value }.toList()
            nodes.firstOrNull { node ->
                val title = TEXT_ATTR_REGEX.find(node)?.groupValues?.get(1)
                    ?.replace('’', '\'')?.replace("&apos;", "'")
                title.equals(SETTING_TITLE, ignoreCase = true)
            }?.let(::boundsOf)?.let { return it }

            val viewport = nodes.firstOrNull { """scrollable="true"""" in it }?.let(::boundsOf) ?: return null
            val nextPage = device.dumpUiHierarchy(viewport.swipe(forward))
            if (nextPage == page) {
                if (!forward) return null
                forward = false
            }
            page = nextPage
        }
        return null
    }

    private fun boundsOf(node: String): Bounds? {
        val (left, top, right, bottom) = BOUNDS_ATTR_REGEX.find(node)?.destructured ?: return null
        return Bounds(left.toInt(), top.toInt(), right.toInt(), bottom.toInt())
    }

    private data class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val centerX get() = (left + right) / 2
        val centerY get() = (top + bottom) / 2

        fun swipe(forward: Boolean): String {
            val inset = (bottom - top) / 10
            val start = if (forward) bottom - inset else top + inset
            val end = if (forward) top + inset else bottom - inset
            return "input swipe $centerX $start $centerX $end 560"
        }
    }
}
