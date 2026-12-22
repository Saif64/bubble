package io.github.saif64.bubble.data

import androidx.room.Room
import io.github.saif64.bubble.BubbleApp
import io.github.saif64.bubble.smart.SmartCategory
import io.github.saif64.bubble.testing.FakeTelephony
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ExpiredTest {
    private val app = RuntimeEnvironment.getApplication() as BubbleApp
    private val store = FakeTelephony.install()
    private val db = Room.inMemoryDatabaseBuilder(app, BubbleDatabase::class.java).allowMainThreadQueries().build()
    private val messages = MessageRepository(app.contentResolver, Dispatchers.Unconfined)
    private val smart = SmartRepository(db.messageMeta(), db.categoryOverrides(), messages, app.graph.settings, Dispatchers.Unconfined)

    @After fun close() = db.close()

    @Test
    fun onlyABusinesssCode_expires() =
        runBlocking {
            val ids = listOf("GOOGLE", "16247", "+8801700000001").map { store.sms(it, "Gate code 4821", 1_000) }
            db.messageMeta().upsertAll(ids.map { MessageMeta("sms", it, SmartCategory.Codes.name) })
            val expired = smart.expired(AppSettings(codeHours = 24), System.currentTimeMillis())
            assertEquals(ids.take(2).toSet(), expired[SmartCategory.Codes]?.toSet())
        }
}
