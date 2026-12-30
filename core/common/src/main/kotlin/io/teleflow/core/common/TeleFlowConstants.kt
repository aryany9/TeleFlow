package io.teleflow.core.common

object TeleFlowConstants {
    const val APP_NAME = "TeleFlow"
    const val APP_VERSION = "0.1.0"
    const val PYTHON_SDK_VERSION = "1.0"
    const val UNOFFICIAL_DISCLOSURE = "This is an unofficial application using the Telegram API."

    const val DEFAULT_SCRIPT_TIMEOUT_MS = 5_000L
    const val MIN_SCRIPT_TIMEOUT_MS = 500L
    const val MAX_SCRIPT_TIMEOUT_MS = 15_000L

    const val DEFAULT_MAX_SCRIPT_BYTES = 65_536
    const val DEFAULT_MAX_QUEUE_SIZE = 128
    const val DEFAULT_MAX_LOGS_PER_EXECUTION = 50
    const val DEFAULT_MAX_NOTIFICATION_TITLE_LEN = 120
    const val DEFAULT_MAX_NOTIFICATION_BODY_LEN = 1_000
    const val DEFAULT_MAX_NOTE_LEN = 500
    const val DEFAULT_MAX_TAGS = 16
    const val DEFAULT_MAX_TAG_LEN = 40
    const val DEFAULT_MAX_LOG_RETENTION = 1_000

    const val DEFAULT_TEMPLATE_ID = "template-loot-finder-v1"
}
