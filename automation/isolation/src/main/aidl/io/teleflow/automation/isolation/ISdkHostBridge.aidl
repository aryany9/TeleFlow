package io.teleflow.automation.isolation;

/**
 * Narrow capability-checked Binder callback exposed by the host app process to the
 * isolated Python worker. All calls are validated on the host side before taking effect.
 */
interface ISdkHostBridge {
    String notify(String title, String message);
    String saveMatch(String note, String tagsJson);
    String log(String message, String level);
}
