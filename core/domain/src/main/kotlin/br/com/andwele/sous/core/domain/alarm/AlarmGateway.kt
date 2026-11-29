package br.com.andwele.sous.core.domain.alarm

import br.com.andwele.sous.core.domain.Outcome

/** The sound a finished timer makes. Implementations live in `:gateway:alarm`. */
interface AlarmGateway {
    /** Rings in a loop until [stop]. Calling it while ringing changes nothing. */
    fun start(): Outcome<Unit>

    /** Silences the alarm. Calling it while silent changes nothing. */
    fun stop(): Outcome<Unit>
}
