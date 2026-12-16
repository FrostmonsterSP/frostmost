package pro.depworks.frostmost.handler

import pro.depworks.frostmost.dto.entities.ProfileItem

object SelectedProfileResolver {
    sealed interface Result {
        data class Found(val guid: String, val profile: ProfileItem) : Result
        data object MissingSelection : Result
        data class MissingProfile(val guid: String) : Result
    }

    fun resolve(): Result {
        val (guid, profile) = MmkvManager.readSelectedProfile() ?: return Result.MissingSelection
        if (profile == null) return Result.MissingProfile(guid)
        return Result.Found(guid, profile)
    }
}
