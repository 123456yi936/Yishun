package com.facealarm.data.secure

import java.nio.ByteBuffer

object EmbeddingCodec {

    fun encode(embedding: FloatArray): ByteArray {
        val buffer = ByteBuffer.allocate(embedding.size * Float.SIZE_BYTES)
        buffer.asFloatBuffer().put(embedding)
        return buffer.array()
    }

    fun decode(bytes: ByteArray): FloatArray {
        val buffer = ByteBuffer.wrap(bytes)
        val floats = FloatArray(bytes.size / Float.SIZE_BYTES)
        buffer.asFloatBuffer().get(floats)
        return floats
    }
}