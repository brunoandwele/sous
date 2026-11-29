package br.com.andwele.sous.core.domain.telemetry

/** Synchronous trace sections, visible in Perfetto/systrace. Sections must begin and end on the same thread. */
interface Tracer {
    fun beginSection(sName: String)

    fun endSection()
}

inline fun <T> Tracer.trace(sName: String, fnBlock: () -> T): T {
    if (!TelemetryFlags.tracesEnabled()) return fnBlock()
    beginSection(sName)
    try {
        return fnBlock()
    } finally {
        endSection()
    }
}
