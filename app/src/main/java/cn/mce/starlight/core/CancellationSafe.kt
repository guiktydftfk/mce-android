package cn.mce.starlight.core

import kotlinx.coroutines.CancellationException

/**
 * v0.4.23：runCatching 的协程安全版本。
 *
 * Kotlin 的 runCatching 会把 CancellationException 也吞成 Result.failure，导致页面/任务已经取消后
 * 仍继续执行回调并写状态。这里对取消异常重新抛出，其它异常仍照常进入 Result。
 */
inline fun <T> runCatchingCancellable(block: () -> T): Result<T> {
    val result = runCatching(block)
    val failure = result.exceptionOrNull()
    if (failure is CancellationException) throw failure
    return result
}
