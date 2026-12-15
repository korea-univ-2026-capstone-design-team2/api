package com.examhelper.api.infrastructure.retry

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import org.springframework.stereotype.Component

@Component
class RetryExecutor {

    suspend fun <T> execute(
        policy: RetryPolicy,
        block: suspend () -> T,
    ): T {
        require(policy.maxAttempts > 0) {
            "maxAttempts must be greater than zero"
        }

        var attempt = 0

        while (true) {
            currentCoroutineContext().ensureActive()

            try {
                return block()

            } catch (ex: CancellationException) {
                throw ex

            } catch (ex: Exception) {
                currentCoroutineContext().ensureActive()

                if (attempt >= policy.maxAttempts - 1 ||
                    !policy.isRetryable(ex)
                ) {
                    throw ex
                }

                delay(policy.backoffMillis(attempt))
                attempt++
            }
        }
    }
}
