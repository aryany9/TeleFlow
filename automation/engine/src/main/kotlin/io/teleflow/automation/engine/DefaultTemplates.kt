package io.teleflow.automation.engine

import io.teleflow.core.common.TeleFlowConstants
import io.teleflow.core.models.Automation
import io.teleflow.core.models.AutomationStatus
import io.teleflow.core.models.ChannelSelectionMode
import io.teleflow.core.models.SdkPermission
import io.teleflow.core.models.TriggerType

/**
 * Default demonstration automation seeded once on first install.
 * Starts inactive (`STOPPED`) so users must explicitly authenticate and start monitoring.
 */
object DefaultTemplates {

    val LOOT_FINDER_SCRIPT = """
def on_message(event, app):

    if "loot" in event.text.casefold():

        app.notify(
            title="Loot detected!",
            message=event.channel_title + "\n" + event.text
        )

        app.save_match(
            event=event,
            note="Keyword loot detected"
        )

        app.log("Matching message detected")
""".trimIndent() + "\n"

    fun createLootFinder(nowMs: Long = System.currentTimeMillis()): Automation = Automation(
        id = TeleFlowConstants.DEFAULT_TEMPLATE_ID,
        name = "Telegram Loot Finder",
        description = "Alerts and saves channel messages containing the keyword \"loot\". Inactive by default — authenticate and press Start to run.",
        script = LOOT_FINDER_SCRIPT,
        sdkVersion = TeleFlowConstants.PYTHON_SDK_VERSION,
        channelSelectionMode = ChannelSelectionMode.ALL_SUBSCRIBED,
        selectedChannelIds = emptySet(),
        triggerType = TriggerType.ON_MESSAGE,
        grantedPermissions = SdkPermission.defaultV1Set,
        status = AutomationStatus.STOPPED,
        createdAtMs = nowMs,
        updatedAtMs = nowMs
    )
}
