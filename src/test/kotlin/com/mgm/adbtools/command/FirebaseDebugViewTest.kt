package com.mgm.adbtools.command

import com.android.ddmlib.IDevice
import com.android.ddmlib.IShellOutputReceiver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

class FirebaseDebugViewTest {
    private val property = "debug.firebase.analytics.app"
    private val app = "com.example.app_v2"

    @Test
    fun `enables from both disabled values and does not change logging`() {
        for (initial in listOf("", ".none.")) {
            var value = initial
            val device = mockDevice { command ->
                when (command) {
                    "getprop $property" -> "$value\n"
                    "pm path '$app'" -> "package:/data/app/base.apk\n"
                    "setprop $property '$app'" -> "".also { value = app }
                    "setprop $property '.none.'" -> "".also { value = ".none." }
                    else -> error("Unexpected shell command: $command")
                }
            }

            assertEquals(app, FirebaseCommand.setDebugApp(device, app, expectedDebugApp = null))
            assertNull(FirebaseCommand.setDebugApp(device, null, expectedDebugApp = app))
        }
    }

    @Test
    fun `preserves a target that changed outside the plugin`() {
        val device = mockDevice { command ->
            check(command == "getprop $property")
            "com.example.other\n"
        }

        assertThrows(IllegalStateException::class.java) {
            FirebaseCommand.setDebugApp(device, app, expectedDebugApp = null)
        }
    }

    @Test
    fun `does not set an app that is missing on the device`() {
        val device = mockDevice { command ->
            check(command == "getprop $property" || command == "pm path '$app'")
            ""
        }

        assertThrows(IllegalStateException::class.java) {
            FirebaseCommand.setDebugApp(device, app, expectedDebugApp = null)
        }
    }

    @Test
    fun `checks the installed package in the foreground Android profile`() {
        var value = ""
        val device = mockDevice { command ->
            when (command) {
                "getprop $property" -> value
                "pm path --user 10 '$app'" -> "package:/data/app/base.apk"
                "setprop $property '$app'" -> "".also { value = app }
                else -> error("Unexpected shell command: $command")
            }
        }

        assertEquals(app, FirebaseCommand.setDebugApp(device, app, expectedDebugApp = null, userId = 10))
    }

    private fun mockDevice(shell: (String) -> String): IDevice {
        val device: IDevice = mock()
        doAnswer { invocation ->
            val output = shell(invocation.getArgument(0)).toByteArray()
            val receiver = invocation.getArgument<IShellOutputReceiver>(1)
            receiver.addOutput(output, 0, output.size)
            receiver.flush()
            null
        }.whenever(device).executeShellCommand(any<String>(), any<IShellOutputReceiver>(), any(), any())
        return device
    }
}
