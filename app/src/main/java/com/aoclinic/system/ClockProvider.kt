package com.aoclinic.system

import javax.inject.Inject
import javax.inject.Singleton

interface ClockProvider {
    fun now(): Long
}

@Singleton
class SystemClockProvider @Inject constructor() : ClockProvider {
    override fun now(): Long = System.currentTimeMillis()
}

/**
 * A clock provider that can be offset by a server-provided time.
 * Useful to prevent issues with incorrect device clocks.
 */
@Singleton
class syncedClockProvider @Inject constructor() : ClockProvider {
    private var offset: Long = 0L

    fun updateOffset(serverTime: Long) {
        offset = serverTime - System.currentTimeMillis()
    }

    override fun now(): Long = System.currentTimeMillis() + offset
}
