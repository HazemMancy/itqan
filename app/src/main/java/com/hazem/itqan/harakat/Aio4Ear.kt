package com.hazem.itqan.harakat

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.Closeable
import java.nio.FloatBuffer
import kotlin.math.min

/** aio-run4-stream-int8.onnx with ONNX Runtime. [close] may be called from any thread, more than once; a [step] after it throws. */
class Aio4Ear(path: String, threads: Int = 2) : Aio4.Ear, Closeable {
    private val env = OrtEnvironment.getEnvironment()
    private val session: OrtSession = OrtSession.SessionOptions().use { o ->
        o.setIntraOpNumThreads(threads)
        o.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        o.addConfigEntry("session.intra_op.allow_spinning", "0")
        env.createSession(path, o)
    }
    private var closed = false
    private var last: OrtSession.Result? = null   // its second and third outputs are the past the next step needs
    private var seen = 0

    @Synchronized override fun reset() { last?.close(); last = null; seen = 0 }

    @Synchronized override fun step(mel: FloatArray): List<FloatArray> {
        check(!closed) { "closed" }
        val old = last
        val own = ArrayList<OnnxTensor>()
        try {
            fun tensor(x: FloatArray, vararg shape: Long) = OnnxTensor.createTensor(env, FloatBuffer.wrap(x), shape).also { own += it }
            val kv = old?.get(1) as OnnxTensor? ?: tensor(FloatArray(17 * 2 * 78 * 512), 17, 2, 78, 512)
            val cv = old?.get(2) as OnnxTensor? ?: tensor(FloatArray(17 * 8 * 512), 17, 8, 512)
            val r = session.run(mapOf("mel" to tensor(mel, 1, 27, 80), "kv" to kv, "cv" to cv, "seen" to tensor(floatArrayOf(min(seen, 78).toFloat()), 1)))
            last = r
            seen += 6
            @Suppress("UNCHECKED_CAST")
            return (r.get(0).value as Array<FloatArray>).toList()
        } finally {
            own.forEach { it.close() }
            if (last !== old) old?.close()
        }
    }

    @Synchronized override fun close() { if (closed) return; reset(); closed = true; session.close() }
}
