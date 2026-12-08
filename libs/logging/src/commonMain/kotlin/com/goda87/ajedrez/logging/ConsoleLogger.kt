package com.goda87.ajedrez.logging

import com.goda87.ajedrez.di.DebugBuild
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn

/** Default [Logger]: standard output, debug builds only. Errors are always printed. */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
public class ConsoleLogger(
    @param:DebugBuild private val isDebug: Boolean,
) : Logger {
    override fun debug(tag: String, message: String) {
        if (isDebug) println("D/$tag: $message")
    }

    override fun info(tag: String, message: String) {
        if (isDebug) println("I/$tag: $message")
    }

    override fun warn(tag: String, message: String, throwable: Throwable?) {
        if (isDebug) println("W/$tag: $message${throwable?.let { "\n${it.stackTraceToString()}" }.orEmpty()}")
    }

    override fun error(tag: String, message: String, throwable: Throwable?) {
        println("E/$tag: $message${throwable?.let { "\n${it.stackTraceToString()}" }.orEmpty()}")
    }
}
