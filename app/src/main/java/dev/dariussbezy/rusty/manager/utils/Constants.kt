package dev.dariussbezy.rusty.manager.utils

import dev.dariussbezy.rusty.manager.BuildConfig

object Constants {
    val TEAM_MEMBERS = listOf(
        TeamMember("Darius", "Team", "dariussbezy"),
    )

    /** People thanked on the About screen; the section is hidden while this is empty. */
    val SPECIAL_THANKS = listOf<TeamMember>()
}

object Intents {

    object Actions {
        const val INSTALL = "${BuildConfig.APPLICATION_ID}.intents.actions.INSTALL"
    }

    object Extras {
        const val VERSION = "${BuildConfig.APPLICATION_ID}.intents.extras.VERSION"
        const val KIND = "${BuildConfig.APPLICATION_ID}.intents.extras.KIND"
    }

    /** What an update notification is about. */
    object Kinds {
        const val RUSTY = "rusty"
        const val MANAGER = "manager"
    }

}

object Channels {
    const val UPDATE = "${BuildConfig.APPLICATION_ID}.notifications.UPDATE"
}

data class TeamMember(
    val name: String,
    val role: String,
    val username: String = name
)