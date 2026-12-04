package com.github.damontecres.wholphin.mpv

/**
 * Stubs out MPVLib in wholphin-mpv
 */
object MPVLib {
    fun setPropertyString(
        key: String,
        value: String,
    ): Unit = throw MpvStubException()

    fun setPropertyInt(
        key: String,
        value: Int,
    ): Unit = throw MpvStubException()

    fun setPropertyDouble(
        key: String,
        value: Double,
    ): Unit = throw MpvStubException()

    fun setPropertyBoolean(
        key: String,
        value: Boolean,
    ): Unit = throw MpvStubException()

    fun observeProperty(
        property: String,
        format: Int,
    ): Unit = throw MpvStubException()

    fun addObserver(o: EventObserver): Unit = throw MpvStubException()

    fun removeObserver(o: EventObserver) = Unit

    interface EventObserver {
        fun eventProperty(property: String)

        fun eventProperty(
            property: String,
            value: Long,
        )

        fun eventProperty(
            property: String,
            value: Boolean,
        )

        fun eventProperty(
            property: String,
            value: String,
        )

        fun eventProperty(
            property: String,
            value: Double,
        )

        fun event(eventId: Int)

        fun eventEndFile(
            reason: Int,
            error: Int,
        )
    }
}
