package org.bonchhub.community.core.ui

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ScreenLoaderTest {
    private fun scope() = TestScope(StandardTestDispatcher())

    @Test
    fun `a first load with nothing cached shows the blocking loader`() = runTest {
        val scope = scope()
        val loader = ScreenLoader(scope)
        val gate = CompletableDeferred<Unit>()

        loader.load(LoadTrigger.INITIAL, hasContent = false) { gate.await() }
        scope.advanceUntilIdle()

        assertTrue(loader.status.value.isLoading)
        assertFalse(loader.status.value.isRefreshing)
    }

    @Test
    fun `a first load with something cached does not blank the page`() = runTest {
        val scope = scope()
        val loader = ScreenLoader(scope)
        val gate = CompletableDeferred<Unit>()

        loader.load(LoadTrigger.INITIAL, hasContent = true) { gate.await() }
        scope.advanceUntilIdle()

        assertFalse(loader.status.value.isLoading)
    }

    @Test
    fun `a background check shows nothing at all`() = runTest {
        val scope = scope()
        val loader = ScreenLoader(scope)
        val gate = CompletableDeferred<Unit>()

        loader.load(LoadTrigger.BACKGROUND, hasContent = false) { gate.await() }
        scope.advanceUntilIdle()

        assertFalse(loader.status.value.isLoading)
        assertFalse(loader.status.value.isRefreshing)
    }

    @Test
    fun `a background failure says nothing`() = runTest {
        val scope = scope()
        val loader = ScreenLoader(scope)

        loader.load(LoadTrigger.BACKGROUND, hasContent = true) { throw IOException("offline") }
        scope.advanceUntilIdle()

        assertNull(loader.status.value.error)
    }

    @Test
    fun `a pull that fails reports the reason`() = runTest {
        val scope = scope()
        val loader = ScreenLoader(scope)

        loader.load(LoadTrigger.USER, hasContent = true) { throw IOException("offline") }
        scope.advanceUntilIdle()

        assertEquals(LoadError.NETWORK, loader.status.value.error)
        assertFalse(loader.status.value.isRefreshing)
    }

    @Test
    fun `anything that is not an IO failure is reported as unknown`() = runTest {
        val scope = scope()
        val loader = ScreenLoader(scope)

        loader.load(LoadTrigger.USER, hasContent = true) { error("boom") }
        scope.advanceUntilIdle()

        assertEquals(LoadError.UNKNOWN, loader.status.value.error)
    }

    @Test
    fun `only one request runs at a time`() = runTest {
        val scope = scope()
        val loader = ScreenLoader(scope)
        val gate = CompletableDeferred<Unit>()
        var calls = 0

        loader.load(LoadTrigger.BACKGROUND, hasContent = false) { calls++; gate.await() }
        scope.advanceUntilIdle()
        loader.load(LoadTrigger.USER, hasContent = false) { calls++; gate.await() }
        scope.advanceUntilIdle()

        assertEquals(1, calls)
    }

    @Test
    fun `a pull arriving mid-flight adopts the request instead of being dropped`() = runTest {
        val scope = scope()
        val loader = ScreenLoader(scope)
        val gate = CompletableDeferred<Unit>()

        loader.load(LoadTrigger.BACKGROUND, hasContent = true) { gate.await() }
        scope.advanceUntilIdle()
        assertFalse(loader.status.value.isRefreshing)

        loader.load(LoadTrigger.USER, hasContent = true) { gate.await() }
        scope.advanceUntilIdle()

        assertTrue(loader.status.value.isRefreshing)
    }

    @Test
    fun `an adopted background request reports its failure to the pull that adopted it`() = runTest {
        val scope = scope()
        val loader = ScreenLoader(scope)
        val gate = CompletableDeferred<Unit>()

        loader.load(LoadTrigger.BACKGROUND, hasContent = true) {
            gate.await()
            throw IOException("offline")
        }
        scope.advanceUntilIdle()
        loader.load(LoadTrigger.USER, hasContent = true) { }
        scope.advanceUntilIdle()

        gate.complete(Unit)
        scope.advanceUntilIdle()

        assertEquals(LoadError.NETWORK, loader.status.value.error)
    }

    @Test
    fun `a retry clears the previous error while it runs`() = runTest {
        val scope = scope()
        val loader = ScreenLoader(scope)

        loader.load(LoadTrigger.USER, hasContent = false) { throw IOException("offline") }
        scope.advanceUntilIdle()
        assertEquals(LoadError.NETWORK, loader.status.value.error)

        val gate = CompletableDeferred<Unit>()
        loader.load(LoadTrigger.INITIAL, hasContent = false) { gate.await() }
        scope.advanceUntilIdle()

        assertNull(loader.status.value.error)
        assertTrue(loader.status.value.isLoading)
    }

    @Test
    fun `a successful load leaves nothing showing`() = runTest {
        val scope = scope()
        val loader = ScreenLoader(scope)

        loader.load(LoadTrigger.USER, hasContent = false) { }
        scope.advanceUntilIdle()

        assertEquals(LoadStatus(), loader.status.value)
    }
}
