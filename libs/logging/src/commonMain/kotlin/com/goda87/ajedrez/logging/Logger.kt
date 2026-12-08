package com.goda87.ajedrez.logging

/**
 * The app's logging seam. Inject it instead of calling `println`, so a shell can route logs to Logcat,
 * OSLog, Crashlytics or Sentry by contributing another binding (`@ContributesBinding(AppScope::class,
 * replaces = [ConsoleLogger::class])`).
 */
public interface Logger {
    public fun debug(tag: String, message: String)

    public fun info(tag: String, message: String)

    public fun warn(tag: String, message: String, throwable: Throwable? = null)

    public fun error(tag: String, message: String, throwable: Throwable? = null)
}
