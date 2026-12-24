package com.mgm.adbtools.command

import com.android.ddmlib.IDevice
import com.mgm.adbtools.ShellOutputReceiver
import com.mgm.adbtools.executeShellCommandWithTimeout

class UninstallAppCommand : Command<String, Unit> {

    override fun execute(p: String, device: IDevice) {
        require(p.matches(Regex("[a-zA-Z0-9_]+(?:\\.[a-zA-Z0-9_]+)*"))) {
            "Invalid application ID: $p"
        }
        val receiver = ShellOutputReceiver()
        device.executeShellCommandWithTimeout("pm uninstall $p", receiver)
        val result = receiver.toString().trim()
        check(result == "Success") {
            "Unable to uninstall $p: ${result.ifEmpty { "Android returned no result" }}"
        }
    }
}
