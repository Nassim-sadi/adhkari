package com.ns.adhkari

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.ns.adhkari.data.AdhkarRepository
import com.ns.adhkari.model.AdhkarPeriod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string and verify offline adhkar dataset`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("أذكاري", appName)

        val repo = AdhkarRepository(context)
        val morning = repo.getItemsForPeriod(AdhkarPeriod.MORNING)
        val evening = repo.getItemsForPeriod(AdhkarPeriod.EVENING)
        val recovery = repo.getRecoveryItems()
        val mini = repo.getMiniAdhkar()

        assertTrue(morning.size >= 18)
        assertTrue(evening.size >= 18)
        assertEquals(3, recovery.size)
        assertTrue(mini.isNotEmpty())
        assertTrue(morning.any { it.id == "morning_asbahna" })
        assertTrue(evening.any { it.id == "evening_amsayna" })
    }
}
