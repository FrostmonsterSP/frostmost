package pro.depworks.frostmost.handler

import pro.depworks.frostmost.dto.ReleaseManifest

/** Decides which release is the newest and whether it updates the installed build. Pure rules, no I/O. */
internal object ReleaseChannel {
    /**
     * The version code comes first: a hotfix of the previous version is committed later than an unstable
     * build, but has a lower code and must not replace it.
     */
    fun newest(manifests: List<ReleaseManifest>): ReleaseManifest? =
        manifests.maxWithOrNull(compareBy({ it.versionCode }, { it.commitTime }))

    /** Whether a release is committed after the installed build. Android refuses a lower version code. */
    fun isUpdate(versionCode: Int, commitTime: Long, installedCode: Int, installedCommitTime: Long): Boolean =
        commitTime > installedCommitTime && versionCode >= installedCode
}
