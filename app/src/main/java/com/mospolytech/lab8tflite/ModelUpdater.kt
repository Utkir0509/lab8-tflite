
package com.mospolytech.lab8tflite

import android.content.Context
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class UpdateResult(
    val oldVersion: Int,
    val newVersion: Int,
    val sha256: String,
    val sizeBytes: Long,
    val downloadMs: Long,
    val modelFile: File
)

object ModelUpdater {
    const val MANIFEST_URL =
        "https://raw.githubusercontent.com/Utkir0509/lab8-tflite/main/remote/manifest.json"

    private fun currentVersion(ctx: Context): Int {
        val f = File(ctx.filesDir, "model_version.txt")
        return if (f.exists()) f.readText().trim().toIntOrNull() ?: 1 else 1
    }

    private fun saveVersion(ctx: Context, v: Int) {
        File(ctx.filesDir, "model_version.txt").writeText(v.toString())
    }

    private fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun download(urlStr: String, out: File): Long {
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        conn.connectTimeout = 20000
        conn.readTimeout = 60000
        conn.instanceFollowRedirects = true
        conn.inputStream.use { input ->
            out.outputStream().use { output -> input.copyTo(output) }
        }
        conn.disconnect()
        return out.length()
    }

    fun updateIfNeeded(ctx: Context): UpdateResult {
        val oldV = currentVersion(ctx)
        val t0 = System.currentTimeMillis()

        val manifestFile = File(ctx.cacheDir, "manifest.json")
        download(MANIFEST_URL, manifestFile)
        val json = JSONObject(manifestFile.readText())
        val remoteV = json.getInt("version")
        val remoteUrl = json.getString("url")
        val expectedSha = json.getString("sha256")

        Log.d("LAB8_UPDATE", "oldVersion=$oldV remoteVersion=$remoteV expectedSha=$expectedSha")

        if (remoteV <= oldV) {
            val existing = File(ctx.filesDir, "current_model.tflite")
            return UpdateResult(oldV, oldV, expectedSha, existing.length(), 0, existing)
        }

        val tmp = File(ctx.filesDir, "model_v${remoteV}.tmp")
        val size = download(remoteUrl, tmp)
        val actualSha = sha256(tmp)

        if (!actualSha.equals(expectedSha, ignoreCase = true)) {
            tmp.delete()
            throw IllegalStateException("SHA-256 mismatch: expected=$expectedSha actual=$actualSha")
        }

        val target = File(ctx.filesDir, "current_model.tflite")
        if (target.exists()) target.delete()
        tmp.renameTo(target)
        saveVersion(ctx, remoteV)

        val dt = System.currentTimeMillis() - t0
        Log.d("LAB8_UPDATE", "SUCCESS old=$oldV new=$remoteV size=$size sha=$actualSha dt=${dt}ms")
        return UpdateResult(oldV, remoteV, actualSha, size, dt, target)
    }
}
