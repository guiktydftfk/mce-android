package cn.mce.starlight.core

import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CancellationException

/** v0.4.23：runCatching 包装不能吞掉协程取消 */
class CancellationSafeTest {

    @Test
    fun cancellationPropagates() {
        assertThrows(CancellationException::class.java) {
            runCatchingCancellable<Unit> { throw CancellationException("cancelled") }
        }
    }

    @Test
    fun otherExceptionsRemainAsResultFailure() {
        val result = runCatchingCancellable<Unit> { throw IllegalStateException("boom") }
        assertTrue(result.isFailure)
    }
}
