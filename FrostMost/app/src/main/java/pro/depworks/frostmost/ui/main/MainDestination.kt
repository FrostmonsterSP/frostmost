package pro.depworks.frostmost.ui.main

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import pro.depworks.frostmost.R

/** Screens the home page opens: from the menu and the wide rail, or from the button they belong to. */
enum class MainDestination(@DrawableRes val iconRes: Int, @StringRes val labelRes: Int) {
    Subscriptions(R.drawable.ic_subscriptions_24dp, R.string.title_sub_setting),
    PerAppProxy(R.drawable.ic_per_apps_24dp, R.string.per_app_proxy_settings),
    Routing(R.drawable.ic_routing_24dp, R.string.routing_settings_title),
    Settings(R.drawable.ic_settings_24dp, R.string.title_settings),
    Appearance(R.drawable.ic_appearance_24dp, R.string.settings_section_view),
    Logcat(R.drawable.ic_logcat_24dp, R.string.title_logcat),
    CheckUpdate(R.drawable.ic_check_update_24dp, R.string.update_check_for_update),
    BackupRestore(R.drawable.ic_restore_24dp, R.string.title_configuration_backup_restore),
    About(R.drawable.ic_about_24dp, R.string.title_about)
}
