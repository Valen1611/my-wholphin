package com.github.damontecres.wholphin.preferences

import com.google.protobuf.CodedOutputStream
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream

/** Fork: settings saved by an older build of the fork can still be read. See FORK_NOTES.md */
class TestSavedPreferences {
    @Test
    fun `splash screen setting saved where upstream now has the trailer app`() {
        val saved = ByteArrayOutputStream()
        CodedOutputStream.newInstance(saved).apply {
            writeInt32(1, 0)
            writeBool(17, true) // show_server_splashscreen up to 1.1.2-46
            writeMessage(16, CardInterfacePreferences.newBuilder().setUnwatchedCount(true).build())
            flush()
        }
        val read = InterfacePreferences.parseFrom(saved.toByteArray())
        assertEquals("", read.trailerApp)
        assertEquals(true, read.cardInterfacePreferences.unwatchedCount)

        val again =
            InterfacePreferences.parseFrom(
                read
                    .toBuilder()
                    .setShowServerSplashscreen(true)
                    .setTrailerApp("app")
                    .build()
                    .toByteArray(),
            )
        assertEquals("app", again.trailerApp)
        assertEquals(true, again.showServerSplashscreen)
    }
}
