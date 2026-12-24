import com.android.ddmlib.IDevice
import com.intellij.openapi.project.Project
import com.mgm.adbtools.AVSB_PACKAGE
import com.mgm.adbtools.clearAppData
import com.mgm.adbtools.forceKillApp
import org.jetbrains.android.sdk.AndroidSdkUtils
import java.util.concurrent.TimeUnit

class ProcessCommand {
    enum class Command {
        REBOOT,
        FORCE_KILL,
        CLEAR_DATA,
    }

    fun execute(command: Command, project: Project, device: IDevice): String = when (command) {
        Command.REBOOT -> {
            val adbPath = AndroidSdkUtils.findAdb(project).adbPath?.path ?: error("ADB executable not found")
            val process = ProcessBuilder(adbPath, "-s", device.serialNumber, "reboot")
                .redirectErrorStream(true)
                .start()
            try {
                check(process.waitFor(10, TimeUnit.SECONDS)) { "ADB reboot timed out" }
                check(process.exitValue() == 0) {
                    "ADB reboot failed: ${process.inputStream.bufferedReader().use { it.readText().trim() }}"
                }
            } finally {
                process.destroy()
            }
            "Reboot requested"
        }
        Command.FORCE_KILL -> {
            device.forceKillApp(AVSB_PACKAGE)
            "Application $AVSB_PACKAGE force killed"
        }
        Command.CLEAR_DATA -> {
            device.clearAppData(AVSB_PACKAGE)
            "Application $AVSB_PACKAGE data cleared"
        }
    }
}
