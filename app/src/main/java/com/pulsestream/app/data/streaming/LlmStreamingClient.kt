package com.pulsestream.app.data.streaming

import kotlinx.coroutines.flow.Flow

interface LlmStreamingClient {
    fun streamCompletion(request: StreamRequest): Flow<StreamEvent>
}
