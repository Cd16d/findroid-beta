package dev.jdtech.jellyfin.models

/** Supported local device lock mechanisms for a saved user account. */
enum class AccountLockType {
    NONE,
    PIN,
    DPAD;

    companion object {
        fun fromValue(value: String?): AccountLockType =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: NONE
    }
}

/** Inactivity duration in background before a locked account requires re-authentication. */
enum class AccountLockTimeout(val durationMs: Long) {
    IMMEDIATE(0L),
    ONE_MINUTE(60_000L),
    FIVE_MINUTES(300_000L),
    NEVER(Long.MAX_VALUE);

    companion object {
        fun fromValue(value: String?): AccountLockTimeout =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: IMMEDIATE
    }
}

/** Directional inputs used for Android TV D-pad passkey sequences. */
enum class DpadDirection {
    UP,
    DOWN,
    LEFT,
    RIGHT,
}

/** Canonical serialized representation of a D-pad sequence for hashing. */
fun List<DpadDirection>.toSecretString(): String = joinToString(",") { it.name }
