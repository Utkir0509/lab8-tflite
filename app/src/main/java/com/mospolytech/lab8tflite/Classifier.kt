
package com.mospolytech.lab8tflite

import android.content.Context
import android.graphics.Bitmap
import org.tensorflow.lite.Interpreter
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

data class Prediction(val label: String, val confidence: Float)

class Classifier(private val context: Context) {
    private var interpreter: Interpreter? = null
    private val labels: List<String> by lazy {
        context.assets.open("labels.txt").bufferedReader().useLines { it.toList() }
    }

    fun loadFromAsset(assetName: String) {
        val file = File(context.filesDir, "bundled_$assetName")
        context.assets.open(assetName).use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        }
        loadFromFile(file)
    }

    fun loadFromFile(file: File) {
        interpreter?.close()
        val mapped: ByteBuffer = FileInputStream(file).channel.map(
            FileChannel.MapMode.READ_ONLY, 0, file.length()
        )
        interpreter = Interpreter(mapped)
    }

    fun classify(bitmap: Bitmap, topK: Int = 3): Pair<List<Prediction>, Double> {
        val t0 = System.nanoTime()
        val resized = Bitmap.createScaledBitmap(bitmap, 224, 224, true)
        val input = ByteBuffer.allocateDirect(1 * 224 * 224 * 3 * 4).order(ByteOrder.nativeOrder())
        val pixels = IntArray(224 * 224)
        resized.getPixels(pixels, 0, 224, 0, 0, 224, 224)
        for (p in pixels) {
            val r = ((p shr 16) and 0xFF)
            val g = ((p shr 8) and 0xFF)
            val b = (p and 0xFF)
            input.putFloat((r - 127.5f) / 127.5f)
            input.putFloat((g - 127.5f) / 127.5f)
            input.putFloat((b - 127.5f) / 127.5f)
        }
        input.rewind()
        val output = Array(1) { FloatArray(1000) }
        interpreter!!.run(input, output)
        val probs = output[0]
        val top = probs.indices.sortedByDescending { probs[it] }.take(topK)
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0
        return top.map { Prediction(labels[it], probs[it]) } to elapsedMs
    }
}
