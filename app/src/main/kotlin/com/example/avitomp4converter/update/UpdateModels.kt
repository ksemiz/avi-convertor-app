package com.example.avitomp4converter.update

data class RemoteVersionInfo(
    val versionName: String,
    val versionCode: Int? = null,
    val apkDownloadUrl: String,
    val sha256: String? = null,
    val notesEn: String? = null,
    val notesTr: String? = null
)

enum class UpdatePhase {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    DOWNLOADING,
    READY_TO_INSTALL,
    PERMISSION_REQUIRED,
    INSTALLING,
    ERROR
}

data class UpdateUiState(
    val currentVersionName: String = "1.2.0",
    val currentVersionCode: Int = 3,
    val autoUpdateEnabled: Boolean = true,
    val phase: UpdatePhase = UpdatePhase.IDLE,
    val availableVersion: RemoteVersionInfo? = null,
    val downloadProgress: Float = 0f,
    val downloadedApkPath: String? = null,
    val errorMessage: String? = null,
    val lastCheckedAtMs: Long = 0L
)

object VersionComparator {

    private val apkVersionRegex = Regex("""(?i)v?(\d+(?:\.\d+)+)(?=\.apk$)""")
    private val semverCleanRegex = Regex("""^[vV]\s*""")

    fun normalizeVersion(raw: String): String {
        return raw.trim().replace(semverCleanRegex, "").substringBefore('+').trim()
    }

    fun compareSemver(aRaw: String, bRaw: String): Int {
        val a = normalizeVersion(aRaw).substringBefore('-')
        val b = normalizeVersion(bRaw).substringBefore('-')
        if (a.isEmpty() && b.isEmpty()) return 0
        if (a.isEmpty()) return -1
        if (b.isEmpty()) return 1

        val aParts = a.split('.').map { it.toIntOrNull() ?: 0 }
        val bParts = b.split('.').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(aParts.size, bParts.size)

        for (i in 0 until maxLen) {
            val av = aParts.getOrElse(i) { 0 }
            val bv = bParts.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return 0
    }

    fun isRemoteNewer(
        currentVersionName: String,
        currentVersionCode: Int,
        remote: RemoteVersionInfo
    ): Boolean {
        val semCmp = compareSemver(remote.versionName, currentVersionName)
        if (semCmp > 0) return true
        if (semCmp < 0) return false
        return remote.versionCode != null && remote.versionCode > currentVersionCode
    }

    fun pickNewest(candidates: List<RemoteVersionInfo>): RemoteVersionInfo? {
        return candidates.maxWithOrNull { left, right ->
            val sem = compareSemver(left.versionName, right.versionName)
            if (sem != 0) {
                sem
            } else {
                (left.versionCode ?: 0).compareTo(right.versionCode ?: 0)
            }
        }
    }

    fun extractVersionFromApkFileName(fileName: String): String? {
        return apkVersionRegex.find(fileName.trim())?.groupValues?.getOrNull(1)
    }
}
