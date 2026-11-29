package br.com.andwele.sous.core.telemetry

import androidx.tracing.Trace
import br.com.andwele.sous.core.domain.telemetry.Tracer

// android.os.Trace throws for section names longer than 127 characters.
private const val MAX_SECTION_NAME_LENGTH = 127

/**
 * Sections go to atrace/Perfetto. On Android 6 a non-debuggable build only records them after
 * `Trace.forceEnableAppTracing()`: the benchmark build type passes [blForceAppTracing] = true.
 */
class AndroidxTracer(blForceAppTracing: Boolean) : Tracer {

    init {
        if (blForceAppTracing) Trace.forceEnableAppTracing()
    }

    override fun beginSection(sName: String) {
        Trace.beginSection(sName.take(MAX_SECTION_NAME_LENGTH))
    }

    override fun endSection() {
        Trace.endSection()
    }
}
