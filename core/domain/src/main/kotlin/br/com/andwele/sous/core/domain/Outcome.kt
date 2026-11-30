package br.com.andwele.sous.core.domain

/**
 * What a gateway call produced. Gateways return this instead of throwing for an expected failure (rule K6):
 * the SDK exception stays inside the gateway and callers handle both cases with an exhaustive `when`.
 */
sealed interface Outcome<out T> {
    data class Success<out T>(val cValue: T) : Outcome<T>
    data class Failure(val enReason: FailureReason) : Outcome<Nothing>
}

/**
 * Why a gateway call failed. A reason, never the SDK message: a message may carry user data, and callers log
 * this value.
 */
enum class FailureReason {
    /** The device lacks what the call needs (a sound file, a service, a codec). */
    UNAVAILABLE,

    /** The service refused the credential: a wrong, revoked or restricted API key. */
    UNAUTHORIZED,

    /** Anything the gateway did not foresee. */
    UNKNOWN,
}
