package com.goda87.ajedrez.logging

/** A [Logger] that discards everything — for tests and previews. */
public object NoOpLogger : Logger {
    override fun debug(tag: String, message: String): Unit = Unit

    override fun info(tag: String, message: String): Unit = Unit

    override fun warn(tag: String, message: String, throwable: Throwable?): Unit = Unit

    override fun error(tag: String, message: String, throwable: Throwable?): Unit = Unit
}
