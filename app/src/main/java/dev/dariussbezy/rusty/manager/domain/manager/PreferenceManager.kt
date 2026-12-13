package dev.dariussbezy.rusty.manager.domain.manager

import android.content.Context
import androidx.annotation.StringRes
import dev.dariussbezy.rusty.manager.BuildConfig
import dev.dariussbezy.rusty.manager.R
import dev.dariussbezy.rusty.manager.domain.manager.base.BasePreferenceManager
import java.util.concurrent.TimeUnit

class PreferenceManager(context: Context) :
    BasePreferenceManager(context.getSharedPreferences("prefs", Context.MODE_PRIVATE)) {

    var packageName by stringPreference("package_name", BuildConfig.MODDED_APP_PACKAGE_NAME)

    /** The launcher name to give the patched app; blank keeps Discord's. */
    var appName by stringPreference("app_name", "Rusty")

    var monet by booleanPreference("monet", false)

    var isDeveloper by booleanPreference("is_developer", false)

    var autoClearCache by booleanPreference("auto_clear_cache", true)

    var theme by enumPreference("theme", Theme.SYSTEM)

    var updateDuration by enumPreference("update_duration", UpdateCheckerDuration.HOURLY)

    var installMethod by enumPreference("install_method", InstallMethod.DEFAULT)

    var logsAlternateBackground by booleanPreference("logs_alternate_bg", true)

    var logsLineWrap by booleanPreference("logs_line_wrap", false)

    /** Offer Rusty prereleases (betas) as well as stable releases. */
    var betaBuilds by booleanPreference("beta_builds", false)

    /** A local Rusty loader (.so) to install instead of the release's; blank downloads it. */
    var customLoader by stringPreference("custom_loader", "")

    var allowDowngrade by booleanPreference("allow_downgrade", false)

    var hasAskedForBatteryOpt by booleanPreference("has_asked_for_battery_opt", false)

}

enum class Theme(@StringRes val labelRes: Int) {
    SYSTEM(R.string.theme_system),
    LIGHT(R.string.theme_light),
    DARK(R.string.theme_dark)
}

enum class UpdateCheckerDuration(@StringRes val labelRes: Int, val time: Long, val unit: TimeUnit) {
    DISABLED(R.string.duration_disabled, 0, TimeUnit.SECONDS),
    QUARTERLY(R.string.duration_fifteen_min, 15, TimeUnit.MINUTES),
    HALF_HOUR(R.string.duration_half_hour, 30, TimeUnit.MINUTES),
    HOURLY(R.string.duration_hourly, 1, TimeUnit.HOURS),
    BIHOURLY(R.string.duration_bihourly, 2, TimeUnit.HOURS),
    TWICE_DAILY(R.string.duration_twice_daily, 12, TimeUnit.HOURS),
    DAILY(R.string.duration_daily, 1, TimeUnit.DAYS),
    WEEKLY(R.string.duration_weekly, 7, TimeUnit.DAYS)
}

enum class InstallMethod(@StringRes val labelRes: Int) {
    DEFAULT(R.string.default_installer),
    SHIZUKU(R.string.shizuku_installer)
}