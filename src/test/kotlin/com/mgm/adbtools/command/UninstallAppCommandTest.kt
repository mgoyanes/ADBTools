package com.mgm.adbtools.command

import com.android.ddmlib.IDevice
import com.android.ddmlib.IShellOutputReceiver
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever

class UninstallAppCommandTest {
    private val applicationId = "com.example.app"

    @Test
    fun `uninstalls the exact package on the supplied device`() {
        UninstallAppCommand().execute(applicationId, deviceResponding("Success\r\n"))
    }

    @Test
    fun `reports Android failures and missing responses`() {
        for (result in listOf("Failure [DELETE_FAILED_DEVICE_POLICY_MANAGER]", "")) {
            val error = assertThrows(IllegalStateException::class.java) {
                UninstallAppCommand().execute(applicationId, deviceResponding(result))
            }
            assertTrue(error.message.orEmpty().contains(result.ifEmpty { "Android returned no result" }))
        }
    }

    @Test
    fun `rejects an invalid application ID before issuing a shell command`() {
        val device: IDevice = mock()
        assertThrows(IllegalArgumentException::class.java) {
            UninstallAppCommand().execute("com.example.app extra", device)
        }
        verifyNoInteractions(device)
    }

    private fun deviceResponding(result: String): IDevice {
        val device: IDevice = mock()
        doAnswer { invocation ->
            check(invocation.getArgument<String>(0) == "pm uninstall $applicationId")
            val output = result.toByteArray()
            invocation.getArgument<IShellOutputReceiver>(1).addOutput(output, 0, output.size)
            null
        }.whenever(device).executeShellCommand(any<String>(), any<IShellOutputReceiver>(), any(), any())
        return device
    }
}
