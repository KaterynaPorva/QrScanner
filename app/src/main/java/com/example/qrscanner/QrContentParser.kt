package com.example.qrscanner

import java.net.URLDecoder

/**
 * Recognises common QR payload formats (URL, Wi-Fi, vCard/MECARD, e-mail, phone, SMS, geo)
 * and falls back to [QrContent.Text] for anything else.
 *
 * Pure Kotlin with no Android dependencies, so it can be covered by plain JVM unit tests.
 */
object QrContentParser {

    private val URL_WITH_SCHEME = Regex("^https?://\\S+$", RegexOption.IGNORE_CASE)
    private val WWW_URL = Regex("^www\\.[a-z0-9-]+(\\.[a-z0-9-]+)*\\.[a-z]{2,}(:\\d+)?(/\\S*)?$", RegexOption.IGNORE_CASE)
    private val EMAIL = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun parse(text: String): QrContent {
        val trimmed = text.trim()
        val upper = trimmed.uppercase()

        val parsed = when {
            upper.startsWith("WIFI:") -> parseWifi(text, trimmed.substring(5))
            upper.startsWith("MAILTO:") -> parseMailto(text, trimmed.substring(7))
            upper.startsWith("MATMSG:") -> parseMatmsg(text, trimmed.substring(7))
            upper.startsWith("TEL:") -> trimmed.substring(4).trim()
                .takeIf { it.isNotEmpty() }?.let { QrContent.Phone(text, it) }
            upper.startsWith("SMSTO:") -> parseSmsto(text, trimmed.substring(6))
            upper.startsWith("SMS:") -> parseSmsUri(text, trimmed.substring(4))
            upper.startsWith("GEO:") -> parseGeo(text, trimmed.substring(4))
            upper.startsWith("BEGIN:VCARD") -> parseVCard(text, trimmed)
            upper.startsWith("MECARD:") -> parseMecard(text, trimmed.substring(7))
            URL_WITH_SCHEME.matches(trimmed) -> QrContent.Url(text, trimmed)
            WWW_URL.matches(trimmed) -> QrContent.Url(text, "https://$trimmed")
            EMAIL.matches(trimmed) -> QrContent.Email(text, trimmed)
            else -> null
        }
        return parsed ?: QrContent.Text(text)
    }

    private fun parseWifi(raw: String, body: String): QrContent? {
        val fields = parseFields(body)
        val ssid = fields["S"]?.takeIf { it.isNotEmpty() } ?: return null
        val security = fields["T"]?.takeIf { it.isNotEmpty() && !it.equals("nopass", ignoreCase = true) }
        return QrContent.Wifi(
            raw = raw,
            ssid = ssid,
            password = fields["P"]?.takeIf { it.isNotEmpty() },
            security = security,
            hidden = fields["H"].equals("true", ignoreCase = true),
        )
    }

    private fun parseMailto(raw: String, body: String): QrContent? {
        val address = decode(body.substringBefore('?')).trim()
        if (address.isEmpty()) return null
        val query = parseQuery(body.substringAfter('?', ""))
        return QrContent.Email(raw, address, query["subject"], query["body"])
    }

    private fun parseMatmsg(raw: String, body: String): QrContent? {
        val fields = parseFields(body)
        val address = fields["TO"]?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return QrContent.Email(
            raw,
            address,
            fields["SUB"]?.takeIf { it.isNotEmpty() },
            fields["BODY"]?.takeIf { it.isNotEmpty() },
        )
    }

    private fun parseSmsto(raw: String, body: String): QrContent? {
        val number = body.substringBefore(':').trim()
        if (number.isEmpty()) return null
        val message = body.substringAfter(':', "").takeIf { it.isNotEmpty() }
        return QrContent.Sms(raw, number, message)
    }

    private fun parseSmsUri(raw: String, body: String): QrContent? {
        val number = decode(body.substringBefore('?')).trim()
        if (number.isEmpty()) return null
        val message = parseQuery(body.substringAfter('?', ""))["body"]
        return QrContent.Sms(raw, number, message)
    }

    private fun parseGeo(raw: String, body: String): QrContent? {
        val coordinates = body.substringBefore('?').substringBefore(';').split(',')
        if (coordinates.size < 2) return null
        val latitude = coordinates[0].trim().toDoubleOrNull() ?: return null
        val longitude = coordinates[1].trim().toDoubleOrNull() ?: return null
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null
        return QrContent.Geo(raw, latitude, longitude)
    }

    private fun parseVCard(raw: String, body: String): QrContent {
        var formattedName: String? = null
        var structuredName: String? = null
        var phone: String? = null
        var email: String? = null

        for (line in body.lines()) {
            val separator = line.indexOf(':')
            if (separator <= 0) continue
            val property = line.substring(0, separator).substringBefore(';').trim().uppercase()
            val value = unescapeVCard(line.substring(separator + 1).trim())
            if (value.isEmpty()) continue
            when (property) {
                "FN" -> formattedName = formattedName ?: value
                "N" -> structuredName = structuredName ?: value.split(';')
                    .take(2).reversed().filter { it.isNotBlank() }.joinToString(" ")
                "TEL" -> phone = phone ?: value
                "EMAIL" -> email = email ?: value
            }
        }
        return QrContent.Contact(raw, formattedName ?: structuredName?.takeIf { it.isNotEmpty() }, phone, email)
    }

    private fun parseMecard(raw: String, body: String): QrContent {
        val fields = parseFields(body)
        val name = fields["N"]?.split(',')?.reversed()?.filter { it.isNotBlank() }
            ?.joinToString(" ") { it.trim() }
        return QrContent.Contact(
            raw,
            name?.takeIf { it.isNotEmpty() },
            fields["TEL"]?.takeIf { it.isNotEmpty() },
            fields["EMAIL"]?.takeIf { it.isNotEmpty() },
        )
    }

    /**
     * Parses `KEY:value;KEY:value;;` lists used by WIFI:, MECARD: and MATMSG: payloads.
     * A backslash escapes the next character (e.g. `\;` inside a password). The first value wins.
     */
    private fun parseFields(body: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        val current = StringBuilder()
        var escaped = false

        fun flush() {
            val field = current.toString()
            current.clear()
            val separator = field.indexOf(':')
            if (separator <= 0) return
            val key = field.substring(0, separator).trim().uppercase()
            result.putIfAbsent(key, field.substring(separator + 1))
        }

        for (c in body) {
            when {
                escaped -> {
                    current.append(c)
                    escaped = false
                }
                c == '\\' -> escaped = true
                c == ';' -> flush()
                else -> current.append(c)
            }
        }
        flush()
        return result
    }

    private fun parseQuery(query: String): Map<String, String> =
        query.split('&')
            .filter { it.contains('=') }
            .associate { decode(it.substringBefore('=')).lowercase() to decode(it.substringAfter('=')) }
            .filterValues { it.isNotEmpty() }

    /** Percent-decodes [value]; `+` stays literal (RFC 6068), unlike form encoding. */
    private fun decode(value: String): String =
        runCatching { URLDecoder.decode(value.replace("+", "%2B"), "UTF-8") }.getOrDefault(value)

    private fun unescapeVCard(value: String): String =
        value.replace("\\n", "\n").replace("\\N", "\n")
            .replace("\\,", ",").replace("\\;", ";").replace("\\\\", "\\")
}
