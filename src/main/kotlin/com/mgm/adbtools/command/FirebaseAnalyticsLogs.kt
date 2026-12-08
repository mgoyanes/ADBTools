package com.mgm.adbtools.command

import com.android.ddmlib.IDevice
import com.intellij.ide.util.PropertiesComponent
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

object FirebaseAnalyticsLogs {
    private const val VERBOSE = "VERBOSE"
    private const val KEY_PREFIX = "com.mgm.adbtools.firebase.logLevels."
    private val tags = listOf("log.tag.FA", "log.tag.FA-SVC")
    private val sessionLevels = ConcurrentHashMap<String, List<String>>()

    fun hasSavedLevels(device: IDevice): Boolean {
        val key = KEY_PREFIX + device.serialNumber
        return sessionLevels.containsKey(key) || PropertiesComponent.getInstance().isValueSet(key)
    }

    @Synchronized
    fun toggle(device: IDevice, restoreRequested: Boolean) {
        val key = KEY_PREFIX + device.serialNumber
        check(hasSavedLevels(device) == restoreRequested) {
            "The saved Analytics log levels changed. Try again."
        }
        val properties = PropertiesComponent.getInstance()
        val bootId = FirebaseCommand.shell(device, "cat /proc/sys/kernel/random/boot_id 2>/dev/null")
            .trim().takeIf { it.isNotEmpty() }
        val saved = properties.getValue(key)?.split(':')
        check(saved == null || bootId != null) { "Could not verify the device boot. Try restoring the log levels again." }
        val previous = sessionLevels[key] ?: saved
            ?.takeIf { it.size == tags.size + 1 && bootId != null && it.first() == bootId }
            ?.drop(1)?.map { String(Base64.getDecoder().decode(it), Charsets.UTF_8) }

        if (previous != null) {
            restore(device, previous)
            sessionLevels.remove(key)
            properties.unsetValue(key)
            return
        }
        if (saved != null) {
            // The previous snapshot belongs to another boot. The device resets volatile log levels.
            properties.unsetValue(key)
            return
        }

        val levels = tags.map { FirebaseCommand.readProperty(device, it) }
        if (bootId == null) {
            sessionLevels[key] = levels
        } else {
            val encoded = levels.map { Base64.getEncoder().encodeToString(it.toByteArray(Charsets.UTF_8)) }
            properties.setValue(key, (listOf(bootId) + encoded).joinToString(":"))
        }
        try {
            tags.forEach { writeLevel(device, it, VERBOSE) }
        } catch (error: Exception) {
            try {
                restore(device, levels)
                sessionLevels.remove(key)
                properties.unsetValue(key)
            } catch (restoreError: Exception) {
                error.addSuppressed(restoreError)
                throw IllegalStateException("Could not enable detailed logs or restore all levels. Use Disable Analytics Logs to retry.", error)
            }
            throw error
        }
    }

    private fun restore(device: IDevice, levels: List<String>) {
        tags.zip(levels).forEach { (tag, level) ->
            // Preserve a level changed by another tool since enabling detailed logs.
            if (FirebaseCommand.readProperty(device, tag) == VERBOSE) {
                writeLevel(device, tag, level)
            }
        }
    }

    private fun writeLevel(device: IDevice, tag: String, level: String) {
        FirebaseCommand.writeProperty(device, tag, level)
        check(FirebaseCommand.readProperty(device, tag) == level) { "The device did not apply the log level for $tag." }
    }
}
