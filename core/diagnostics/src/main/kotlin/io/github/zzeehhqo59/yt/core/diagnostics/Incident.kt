package io.github.zzeehhqo59.yt.core.diagnostics

enum class ResearchScreen { STARTUP, HOME, SHORTS, WATCH, FULLSCREEN, MINI, BROWSE, BACKGROUND, UNKNOWN }
enum class IncidentThread { MAIN, WORKER, SYSTEM }
enum class Fault { STATE, ARGUMENT, NULL, INDEX, MEMORY, SECURITY, STACK, IO, OTHER, SYSTEM }

/** No exception message, raw stack, thread name, filename, URL or user-supplied text. */
data class Incident(val screen: ResearchScreen, val thread: IncidentThread, val fault: Fault, val site: String = "-") {
    init { require(site == "-" || SITE.matches(site)) }
    internal fun encode() = listOf(screen.name, thread.name, fault.name, site).joinToString(",")
    fun summary() = "screen=$screen | thread=$thread | fault=$fault | site=$site"

    companion object {
        private val SITE = Regex("(?:yt|media3|compose|android|java|kotlin)\\.[A-Za-z0-9_$]{1,64}\\.[A-Za-z0-9_$-]{1,56}:[0-9]{1,8}")
        internal fun decode(value: String): Incident {
            val fields = value.split(',')
            require(fields.size == 4)
            return Incident(ResearchScreen.valueOf(fields[0]), IncidentThread.valueOf(fields[1]),
                Fault.valueOf(fields[2]), fields[3])
        }

        fun capture(screen: ResearchScreen, main: Boolean, error: Throwable): Incident {
            val chain = generateSequence(error) { it.cause }.take(6).toList()
            val root = chain.last()
            val fault = when (root) {
                is OutOfMemoryError -> Fault.MEMORY
                is StackOverflowError -> Fault.STACK
                is IllegalStateException -> Fault.STATE
                is NullPointerException -> Fault.NULL
                is IndexOutOfBoundsException -> Fault.INDEX
                is IllegalArgumentException -> Fault.ARGUMENT
                is SecurityException -> Fault.SECURITY
                is java.io.IOException -> Fault.IO
                else -> Fault.OTHER
            }
            val frames = chain.asReversed().asSequence().flatMap { it.stackTrace.take(32).asSequence() }
            val sites = frames.mapNotNull {
                val group = when {
                    it.className.startsWith("io.github.zzeehhqo59.yt.") -> "yt"
                    it.className.startsWith("androidx.media3.") -> "media3"
                    it.className.startsWith("androidx.compose.") -> "compose"
                    it.className.startsWith("android.") -> "android"
                    it.className.startsWith("java.") -> "java"
                    it.className.startsWith("kotlin.") -> "kotlin"
                    else -> return@mapNotNull null
                }
                val type = it.className.substringAfterLast('.').take(64)
                val name = it.methodName.take(56)
                "$group.$type.$name:${it.lineNumber.coerceAtLeast(0)}".takeIf(SITE::matches)
            }.toList()
            return Incident(screen, if (main) IncidentThread.MAIN else IncidentThread.WORKER, fault,
                sites.firstOrNull { it.startsWith("yt.") } ?: sites.firstOrNull() ?: "-")
        }
    }
}
