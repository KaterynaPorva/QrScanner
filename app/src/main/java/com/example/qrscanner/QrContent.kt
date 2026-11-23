package com.example.qrscanner

/**
 * Structured representation of the data encoded in a QR code.
 * [raw] always holds the original, unmodified scanned text.
 */
sealed class QrContent {
    abstract val raw: String

    data class Url(override val raw: String, val url: String) : QrContent()

    data class Email(
        override val raw: String,
        val address: String,
        val subject: String? = null,
        val body: String? = null,
    ) : QrContent()

    data class Phone(override val raw: String, val number: String) : QrContent()

    data class Sms(override val raw: String, val number: String, val message: String? = null) : QrContent()

    data class Wifi(
        override val raw: String,
        val ssid: String,
        val password: String? = null,
        val security: String? = null,
        val hidden: Boolean = false,
    ) : QrContent()

    data class Geo(override val raw: String, val latitude: Double, val longitude: Double) : QrContent()

    data class Contact(
        override val raw: String,
        val name: String? = null,
        val phone: String? = null,
        val email: String? = null,
    ) : QrContent()

    data class Text(override val raw: String) : QrContent()
}
