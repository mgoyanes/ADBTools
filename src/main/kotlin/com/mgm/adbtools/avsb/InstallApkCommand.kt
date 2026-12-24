package com.mgm.adbtools.avsb

import com.android.ddmlib.IDevice
import com.intellij.openapi.diagnostic.Logger
import com.mgm.adbtools.ShellOutputReceiver
import com.mgm.adbtools.command.Command
import com.mgm.adbtools.executeShellCommandWithTimeout
import java.util.UUID

class InstallApkCommand : Command<String, Unit> {
    private val logger = Logger.getInstance(InstallApkCommand::class.java)

    override fun execute(p: String, device: IDevice) {
        val remotePath = "/data/local/tmp/adbtools-${UUID.randomUUID()}.apk"
        try {
            device.pushFile(p, remotePath)
            val receiver = ShellOutputReceiver()
            device.executeShellCommandWithTimeout("pm install -r -t $remotePath", receiver, timeout = 120)
            val result = receiver.toString().trim()
            check(result == "Success") {
                "App not installed: ${result.ifEmpty { "Android returned no result" }}"
            }
        } finally {
            try {
                device.executeShellCommandWithTimeout("rm -f $remotePath", ShellOutputReceiver())
            } catch (error: Exception) {
                logger.warn("Could not remove temporary APK from the device", error)
            }
        }
    }
}
