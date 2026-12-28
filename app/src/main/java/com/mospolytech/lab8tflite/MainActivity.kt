
package com.mospolytech.lab8tflite

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.io.File
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {
    private lateinit var classifier: Classifier
    private lateinit var tvVersion: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvMeta: TextView
    private lateinit var tvResults: TextView
    private val exec = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvVersion = findViewById(R.id.tvVersion)
        tvStatus = findViewById(R.id.tvStatus)
        tvMeta = findViewById(R.id.tvMeta)
        tvResults = findViewById(R.id.tvResults)

        classifier = Classifier(this)

        findViewById<Button>(R.id.btnV1).setOnClickListener { runV1() }
        findViewById<Button>(R.id.btnUpdate).setOnClickListener { runUpdateAndInfer() }
        findViewById<Button>(R.id.btnV2).setOnClickListener { runV2IfAvailable() }

        when (intent.getStringExtra("mode")) {
            "v1" -> runV1()
            "update" -> runUpdateAndInfer()
            else -> runV1()
        }
    }

    private fun loadBitmapFromAssets(name: String): Bitmap {
        return assets.open(name).use { BitmapFactory.decodeStream(it) }
    }

    private fun runV1() {
        exec.execute {
            try {
                classifier.loadFromAsset("model_v1.tflite")
                val bitmap = loadBitmapFromAssets("beagle.jpg")
                val (preds, ms) = classifier.classify(bitmap)
                val text = preds.mapIndexed { i, p -> "#${i+1} ${p.label} — %.2f%%".format(p.confidence * 100) }.joinToString("\n")
                Log.d("LAB8_RESULT_V1", "latency=${ms}ms | " + preds.joinToString { "${it.label}=${it.confidence}" })
                runOnUiThread {
                    tvVersion.text = "Версия модели: v1 (bundled)"
                    tvStatus.text = "Инференс выполнен (bundled v1)"
                    tvMeta.text = "Файл: beagle.jpg | Инференс: %.1f мс".format(ms)
                    tvResults.text = text
                }
            } catch (e: Exception) {
                Log.e("LAB8_V1", "error", e)
            }
        }
    }

    private fun runUpdateAndInfer() {
        exec.execute {
            try {
                val upd = ModelUpdater.updateIfNeeded(this)
                Log.d("LAB8_UPDATE_RESULT", "old=${upd.oldVersion} new=${upd.newVersion} sha=${upd.sha256} size=${upd.sizeBytes} ms=${upd.downloadMs}")
                classifier.loadFromFile(upd.modelFile)
                val bitmap = loadBitmapFromAssets("beagle.jpg")
                val (preds, ms) = classifier.classify(bitmap)
                val flower = classifier.classify(loadBitmapFromAssets("flower.jpg")).first
                Log.d("LAB8_RESULT_V2", "latency=${ms}ms | " + preds.joinToString { "${it.label}=${it.confidence}" })
                Log.d("LAB8_RESULT_V2_FLOWER", flower.joinToString { "${it.label}=${it.confidence}" })
                val text = preds.mapIndexed { i, p -> "#${i+1} ${p.label} — %.2f%%".format(p.confidence * 100) }.joinToString("\n")
                runOnUiThread {
                    tvVersion.text = "Версия модели: v${upd.newVersion} (скачана с сервера)"
                    tvStatus.text = "Модель обновлена: v${upd.oldVersion} → v${upd.newVersion} | SHA-256 OK"
                    tvMeta.text = "Файл: beagle.jpg | Инференс: %.1f мс | Загрузка: %d мс".format(ms, upd.downloadMs)
                    tvResults.text = text
                }
            } catch (e: Exception) {
                Log.e("LAB8_UPDATE", "error", e)
                runOnUiThread {
                    tvStatus.text = "Ошибка обновления (rollback к v1): ${e.message}"
                }
            }
        }
    }

    private fun runV2IfAvailable() {
        exec.execute {
            val f = File(filesDir, "current_model.tflite")
            if (!f.exists()) return@execute
            classifier.loadFromFile(f)
            val (preds, ms) = classifier.classify(loadBitmapFromAssets("beagle.jpg"))
            val text = preds.mapIndexed { i, p -> "#${i+1} ${p.label} — %.2f%%".format(p.confidence * 100) }.joinToString("\n")
            runOnUiThread {
                tvVersion.text = "Версия модели: v2 (обновлённая)"
                tvStatus.text = "Инференс выполнен (updated v2)"
                tvMeta.text = "Файл: beagle.jpg | Инференс: %.1f мс".format(ms)
                tvResults.text = text
            }
        }
    }
}
