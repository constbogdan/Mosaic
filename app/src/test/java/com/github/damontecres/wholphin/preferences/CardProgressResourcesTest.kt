package com.github.damontecres.wholphin.preferences

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.github.damontecres.wholphin.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class CardProgressResourcesTest {
    @Test
    fun progressSubtitlesUseTheApplicationOwnedLabel() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val subtitles = context.resources.getStringArray(R.array.watch_progress_subtitles)
        assertEquals(7, subtitles.size)
        assertEquals(context.getString(R.string.download_status_in_progress), subtitles[0])
        assertEquals(context.getString(R.string.download_status_in_progress), subtitles[1])
        assertEquals(listOf("", "", "", "", ""), subtitles.drop(2))
    }
}
