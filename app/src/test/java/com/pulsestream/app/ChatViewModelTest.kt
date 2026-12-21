package com.pulsestream.app

import com.pulsestream.app.data.streaming.LlmStreamingClient
import com.pulsestream.app.data.streaming.StreamEvent
import com.pulsestream.app.data.streaming.StreamRequest
import com.pulsestream.app.telemetry.NoOpFrameTracker
import com.pulsestream.app.ui.chat.AppSettings
import com.pulsestream.app.ui.chat.ChatViewModel
import com.pulsestream.app.ui.chat.MessageRole
import com.pulsestream.app.ui.chat.MessageStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `streams tokens, computes TTFT, and completes cleanly`() = runTest {
        var fakeNanos = 1_000_000_000L
        val fakeClient = object : LlmStreamingClient {
            override fun streamCompletion(request: StreamRequest): Flow<StreamEvent> = flow {
                emit(StreamEvent.Started(1_000_000_000L))
                fakeNanos = 1_150_000_000L // +150ms TTFT
                emit(StreamEvent.Delta("Hello ", fakeNanos))
                fakeNanos = 1_200_000_000L
                emit(StreamEvent.Delta("world", fakeNanos))
                emit(StreamEvent.Completed("stop"))
            }
        }

        val vm = ChatViewModel(
            mockClient = fakeClient,
            liveClient = fakeClient,
            frameTracker = NoOpFrameTracker,
            nanoTimeProvider = { fakeNanos }
        )
        vm.updateSettings(AppSettings(frameCoalescingEnabled = false))

        vm.sendPrompt("Hi")
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isStreaming)
        assertEquals(2, state.messages.size)
        assertEquals(MessageRole.USER, state.messages[0].role)

        val assistant = state.messages[1]
        assertEquals(MessageStatus.COMPLETED, assistant.status)
        assertEquals("Hello world", assistant.rawText)
        assertNotNull(assistant.metrics)
        assertEquals(150L, assistant.metrics?.ttftMs)
    }

    @Test
    fun `cancelStreaming preserves partial text and allows retry`() = runTest {
        var attempts = 0
        val fakeClient = object : LlmStreamingClient {
            override fun streamCompletion(request: StreamRequest): Flow<StreamEvent> = flow {
                attempts++
                emit(StreamEvent.Started(0L))
                emit(StreamEvent.Delta("Partial ", 50_000_000L))
                if (attempts == 1) {
                    delay(5_000L)
                    emit(StreamEvent.Delta("never reached", 5_050_000_000L))
                } else {
                    emit(StreamEvent.Delta("complete!", 100_000_000L))
                    emit(StreamEvent.Completed("stop"))
                }
            }
        }

        val vm = ChatViewModel(
            mockClient = fakeClient,
            liveClient = fakeClient,
            frameTracker = NoOpFrameTracker,
            nanoTimeProvider = { 100_000_000L }
        )
        vm.updateSettings(AppSettings(frameCoalescingEnabled = false))

        vm.sendPrompt("Test cancel")
        advanceTimeBy(100L)
        assertTrue(vm.uiState.value.isStreaming)

        vm.cancelStreaming()
        advanceUntilIdle()

        val cancelledMsg = vm.uiState.value.messages[1]
        assertEquals(MessageStatus.CANCELLED, cancelledMsg.status)
        assertEquals("Partial ", cancelledMsg.rawText)

        vm.retryMessage(cancelledMsg.id)
        advanceUntilIdle()

        val retriedMsg = vm.uiState.value.messages[1]
        assertEquals(MessageStatus.COMPLETED, retriedMsg.status)
        assertEquals("Partial complete!", retriedMsg.rawText)
    }
}
