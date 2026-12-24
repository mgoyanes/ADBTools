package com.mgm.adbtools.command

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FirebaseForegroundAppTest {

    @Test
    fun `reads the Android 10 resumed activity marker`() {
        val output = "ResumedActivity:ActivityRecord{67a278e u0 com.example.phone/.MainActivity t90}"

        assertEquals(FirebaseCommand.ForegroundApp("com.example.phone", 0), FirebaseCommand.parseForegroundApp(output))
    }

    @Test
    fun `reads the installed variant from the Samsung activity record`() {
        val output = "mResumedActivity: ActivityRecord{67a278e u0 wit.sire.mSeller.debug/wit.sire.mSeller.ui.MainActivity t90}"

        assertEquals(FirebaseCommand.ForegroundApp("wit.sire.mSeller.debug", 0), FirebaseCommand.parseForegroundApp(output))
    }

    @Test
    fun `prefers the top resumed app across profiles and retains digits and underscores`() {
        val output = """
            mResumedActivity: ActivityRecord{123 u0 com.example.phone/.MainActivity t1}
            topResumedActivity=ActivityRecord{456 u10 com.example.app_v2/.MainActivity t2}
        """.trimIndent()

        assertEquals(FirebaseCommand.ForegroundApp("com.example.app_v2", 10), FirebaseCommand.parseForegroundApp(output))
    }

    @Test
    fun `does not guess between multiple resumed apps`() {
        val output = """
            mResumedActivity: ActivityRecord{123 u0 com.example.phone/.MainActivity t1}
            mResumedActivity: ActivityRecord{456 u10 com.example.work/.MainActivity t2}
        """.trimIndent()

        assertNull(FirebaseCommand.parseForegroundApp(output))
        assertNull(FirebaseCommand.parseForegroundApp("topResumedActivity: null"))
    }
}
