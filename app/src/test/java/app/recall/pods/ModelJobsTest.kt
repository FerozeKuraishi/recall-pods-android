package app.recall.pods

import androidx.work.WorkInfo
import app.recall.pods.work.ModelDownloadWorker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class ModelJobsTest {

    @Test
    fun pickCurrentWork_prefersUnfinished() {
        val a = UUID.randomUUID()
        val b = UUID.randomUUID()
        val infos = listOf(
            WorkInfo(id = a, state = WorkInfo.State.SUCCEEDED, tags = setOf("model:a"), runAttemptCount = 0),
            WorkInfo(id = b, state = WorkInfo.State.ENQUEUED, tags = setOf("model:b"), runAttemptCount = 0),
        )
        assertEquals(b, ModelDownloadWorker.pickCurrentWork(infos, null)?.id)
        assertEquals(b, ModelDownloadWorker.pickCurrentWork(infos, a)?.id)
    }

    @Test
    fun pickCurrentWork_fallsBackToFollowingId() {
        val a = UUID.randomUUID()
        val b = UUID.randomUUID()
        val infos = listOf(
            WorkInfo(id = a, state = WorkInfo.State.SUCCEEDED, tags = setOf("model:a"), runAttemptCount = 0),
            WorkInfo(id = b, state = WorkInfo.State.CANCELLED, tags = setOf("model:b"), runAttemptCount = 0),
        )
        assertEquals(a, ModelDownloadWorker.pickCurrentWork(infos, a)?.id)
    }

    @Test
    fun pickCurrentWork_returnsNullWhenNoMatch() {
        val a = UUID.randomUUID()
        val infos = listOf(
            WorkInfo(id = a, state = WorkInfo.State.SUCCEEDED, tags = setOf("model:a"), runAttemptCount = 0),
            WorkInfo(id = UUID.randomUUID(), state = WorkInfo.State.CANCELLED, tags = setOf("model:b"), runAttemptCount = 0),
        )
        assertNull(ModelDownloadWorker.pickCurrentWork(infos, null))
        assertNull(ModelDownloadWorker.pickCurrentWork(infos, UUID.randomUUID()))
        assertNull(ModelDownloadWorker.pickCurrentWork(emptyList(), null))
    }

    @Test
    fun shouldWake_enqueuedWithAttempts() {
        assertTrue(ModelDownloadWorker.shouldWake(WorkInfo.State.ENQUEUED, 1))
        assertFalse(ModelDownloadWorker.shouldWake(WorkInfo.State.ENQUEUED, 0))
        assertFalse(ModelDownloadWorker.shouldWake(WorkInfo.State.RUNNING, 3))
        assertFalse(ModelDownloadWorker.shouldWake(WorkInfo.State.BLOCKED, 2))
        assertFalse(ModelDownloadWorker.shouldWake(WorkInfo.State.CANCELLED, 4))
    }

    @Test
    fun writerLock_sameInstanceForSameId() {
        assertSame(ModelDownloadWorker.writerLock("a"), ModelDownloadWorker.writerLock("a"))
        assertNotSame(ModelDownloadWorker.writerLock("a"), ModelDownloadWorker.writerLock("b"))
    }

    @Test
    fun modelIdOf_extractsFromTag() {
        val tagged = WorkInfo(id = UUID.randomUUID(), state = WorkInfo.State.ENQUEUED, tags = setOf("model:gemma"), runAttemptCount = 0)
        assertEquals("gemma", ModelDownloadWorker.modelIdOf(tagged))
        val untagged = WorkInfo(id = UUID.randomUUID(), state = WorkInfo.State.ENQUEUED, tags = emptySet(), runAttemptCount = 0)
        assertNull(ModelDownloadWorker.modelIdOf(untagged))
    }
}
