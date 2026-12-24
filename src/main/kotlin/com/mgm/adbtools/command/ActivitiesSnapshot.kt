package com.mgm.adbtools.command

import com.mgm.adbtools.ACTIVITY_PREFIX_DELIMITER

data class ActivityHistEntry(
    val appPackage: String,
    val activity: String,
    val histPosition: Int,
    val isCurrent: Boolean,
    val hasLiveProcess: Boolean,
    val rawLine: String
)

/**
 * Parses the raw output of `dumpsys activity activities` (unfiltered - no on-device grep) into
 * one entry per `Hist #N` line, including whether each has a live process.
 *
 * A live process shows up as an `app=ProcessRecord{...}` line before the next Hist/Task boundary
 * in the same dump. This avoids the separate `dumpsys activity <component>` round trip per
 * activity that GetBackStackCommand/GetApplicationBackStackCommand used to make to determine
 * kill state - that per-component query was measured (real device, Pixel 4a) at ~5s per call
 * regardless of whether the target activity was actually alive or killed, while this bulk dump
 * consistently takes well under 100ms even unfiltered.
 */
object ActivitiesSnapshot {
    private const val PROCESS_MARKER = "app=ProcessRecord"
    private val taskHeader = Regex("""^\* Task(?:Record)?\{""")
    private val taskVisibility = Regex("""\svisible=(true|false)\b""")
    private val historyRow = Regex(
        """^\* Hist\s+#(\d+):\s+ActivityRecord\{([^\s}]+)\s+u\d+\s+([\w.]+)/([\w.$]+)"""
    )
    private val resumedActivity = Regex(
        """^(?:topResumedActivity|mResumedActivity|ResumedActivity)\s*[:=]\s*ActivityRecord\{([^\s}]+)"""
    )

    fun parse(dumpsysActivitiesOutput: String): List<ActivityHistEntry> {
        val entries = mutableListOf<PendingEntry>()
        val resumedIds = mutableSetOf<String>()
        var taskVisible: Boolean? = null
        var isTopOfTask = false
        var pending: PendingEntry? = null

        fun flushPending() {
            pending?.let(entries::add)
            pending = null
        }

        dumpsysActivitiesOutput.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()

            when {
                taskHeader.containsMatchIn(line) -> {
                    flushPending()
                    taskVisible = taskVisibility.find(line)?.groupValues?.get(1)?.toBoolean()
                    isTopOfTask = true
                }
                line.startsWith("* Hist") -> {
                    flushPending()
                    historyRow.find(line)?.destructured?.let { (position, id, appPackage, activityName) ->
                        val activity = if (activityName.startsWith(ACTIVITY_PREFIX_DELIMITER)) {
                            "$appPackage$activityName"
                        } else {
                            activityName
                        }
                        pending = PendingEntry(appPackage, activity, position.toInt(), id, taskVisible, isTopOfTask, line)
                    }
                    isTopOfTask = false
                }
                line.contains(PROCESS_MARKER) -> pending?.hasLiveProcess = true
                else -> resumedActivity.find(line)?.groupValues?.get(1)?.let(resumedIds::add)
            }
        }
        flushPending()

        return entries.map { it.toEntry(resumedIds) }
    }

    private class PendingEntry(
        val appPackage: String,
        val activity: String,
        val histPosition: Int,
        val id: String,
        val taskVisible: Boolean?,
        val isTopOfTask: Boolean,
        val rawLine: String,
        var hasLiveProcess: Boolean = false
    ) {
        fun toEntry(resumedIds: Set<String>): ActivityHistEntry {
            // TaskRecord headers on older Android versions omit visibility.
            val isCurrent = taskVisible?.let { it && isTopOfTask } ?: (id in resumedIds)
            return ActivityHistEntry(appPackage, activity, histPosition, isCurrent, hasLiveProcess, rawLine)
        }
    }
}
