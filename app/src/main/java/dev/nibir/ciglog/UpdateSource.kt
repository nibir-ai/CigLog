package dev.nibir.ciglog

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

private const val LATEST = "https://api.github.com/repos/nibir-ai/CigLog/releases/latest"
private const val DOWNLOAD = "https://github.com/nibir-ai/CigLog/releases/download"
private const val APK = "CigLog.apk"
private const val MAX_APK_SIZE = 64L * 1024 * 1024

internal class InvalidUpdate : Exception()

internal data class UpdateRelease(val version: String, val bytes: Long, val digest: String, val highlights: List<String> = emptyList()) {
    init {
        versionParts(version)
        require(bytes in 1..MAX_APK_SIZE && digest.matches(Regex("sha256:[0-9a-f]{64}")))
    }
    val url get() = "$DOWNLOAD/v$version/$APK"
}

private fun versionParts(version: String): List<Int> {
    require(version.matches(Regex("[0-9]+[.][0-9]+[.][0-9]+")))
    return version.split('.').map { it.toInt() }
}

internal fun isNewer(candidate: String, installed: String): Boolean {
    val a = versionParts(candidate)
    val b = versionParts(installed)
    val index = a.indices.firstOrNull { a[it] != b[it] } ?: return false
    return a[index] > b[index]
}

// Only the fixed GitHub release endpoint and its HTTPS asset redirects are needed.
private fun <T> fetch(address: String, read: (InputStream) -> T): T {
    var url = URL(address)
    repeat(4) {
        require(url.protocol == "https" && url.userInfo == null && url.port in listOf(-1, 443))
        require(url.host in setOf("api.github.com", "github.com", "release-assets.githubusercontent.com",
            "objects.githubusercontent.com", "github-releases.githubusercontent.com"))
        val connection = url.openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 12000
            connection.readTimeout = 20000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("User-Agent", "CigLog-Android")
            when (connection.responseCode) {
                200 -> return connection.inputStream.use(read)
                301, 302, 303, 307, 308 -> url = URL(url, requireNotNull(connection.getHeaderField("Location")))
                else -> throw java.io.IOException("GitHub returned HTTP ${connection.responseCode}")
            }
        } finally {
            connection.disconnect()
        }
    }
    throw java.io.IOException("Too many redirects")
}

internal fun latestUpdate(): UpdateRelease? = fetch(LATEST) { input ->
    val reader = input.bufferedReader()
    val text = StringBuilder()
    val buffer = CharArray(8192)
    while (true) {
        val n = reader.read(buffer)
        if (n < 0) break
        require(text.length + n <= 512 * 1024)
        text.append(buffer, 0, n)
    }
    parseUpdate(text.toString(), BuildConfig.VERSION_NAME)
}

internal fun parseUpdate(text: String, installed: String): UpdateRelease? {
    val release = JSONObject(text)
    if (release.getBoolean("draft") || release.getBoolean("prerelease")) return null
    val version = release.getString("tag_name").removePrefix("v")
    if (!isNewer(version, installed)) return null
    val assets = release.getJSONArray("assets")
    val apk = (0 until assets.length()).map { assets.getJSONObject(it) }.single {
        it.getString("name") == APK && it.getString("state") == "uploaded"
    }
    val highlights = release.optString("body").lineSequence().filter { it.startsWith("- ") }
        .take(3).map { it.drop(2).replace("**", "").take(220) }.toList()
    return UpdateRelease(version, apk.getLong("size"), apk.getString("digest"), highlights).also {
        require(apk.getString("browser_download_url") == it.url)
    }
}

internal fun UpdateRelease.copyVerified(input: InputStream, output: OutputStream, progress: (Int) -> Unit) {
    val hash = MessageDigest.getInstance("SHA-256")
    var total = 0L
    val buffer = ByteArray(32 * 1024)
    while (true) {
        val n = input.read(buffer)
        if (n < 0) break
        total += n
        if (total > bytes) throw InvalidUpdate()
        hash.update(buffer, 0, n)
        output.write(buffer, 0, n)
        progress((100 * total / bytes).toInt())
    }
    val actual = hash.digest().joinToString("") { "%02x".format(it) }
    if (total != bytes || digest != "sha256:$actual") throw InvalidUpdate()
}

@Suppress("DEPRECATION")
private fun verifyPackage(context: Context, file: File, release: UpdateRelease) {
    val manager = context.packageManager
    val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
        else PackageManager.GET_SIGNATURES
    fun PackageInfo.signers() = if (Build.VERSION.SDK_INT >= 28)
        signingInfo?.apkContentsSigners?.toSet().orEmpty() else signatures?.toSet().orEmpty()

    val installed = manager.getPackageInfo(context.packageName, flags)
    val candidate = manager.getPackageArchiveInfo(file.path, flags) ?: throw InvalidUpdate()
    val signers = installed.signers()
    if (candidate.packageName != installed.packageName || candidate.versionName != release.version ||
        PackageInfoCompat.getLongVersionCode(candidate) <= PackageInfoCompat.getLongVersionCode(installed) ||
        signers.isEmpty() || candidate.signers() != signers) throw InvalidUpdate()
}

internal fun downloadUpdate(context: Context, release: UpdateRelease, progress: (Int) -> Unit): File {
    val dir = File(context.cacheDir, "updates").apply { mkdirs() }
    val part = File.createTempFile("download-", ".apk", dir)
    try {
        fetch(release.url) { input ->
            part.outputStream().use { output -> release.copyVerified(input, output, progress) }
        }
        verifyPackage(context, part, release)
        val apk = File(dir, APK)
        check(part.renameTo(apk))
        return apk
    } finally {
        part.delete()
    }
}
