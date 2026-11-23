package com.example.qrscanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QrContentParserTest {

    @Test
    fun `url with scheme is recognised`() {
        val result = QrContentParser.parse("https://example.com/path?q=1")
        assertEquals(QrContent.Url("https://example.com/path?q=1", "https://example.com/path?q=1"), result)
    }

    @Test
    fun `www url without scheme gets https prefix`() {
        val result = QrContentParser.parse("www.google.com")
        assertTrue(result is QrContent.Url)
        assertEquals("https://www.google.com", (result as QrContent.Url).url)
    }

    @Test
    fun `file name is not treated as url`() {
        assertTrue(QrContentParser.parse("report.pdf") is QrContent.Text)
    }

    @Test
    fun `wifi with escaped characters is parsed`() {
        val result = QrContentParser.parse("WIFI:T:WPA;S:My\\;Net;P:pa\\:ss\\\\word;H:true;;")
        assertTrue(result is QrContent.Wifi)
        result as QrContent.Wifi
        assertEquals("My;Net", result.ssid)
        assertEquals("pa:ss\\word", result.password)
        assertEquals("WPA", result.security)
        assertTrue(result.hidden)
    }

    @Test
    fun `open wifi has no password or security`() {
        val result = QrContentParser.parse("WIFI:T:nopass;S:Cafe;;") as QrContent.Wifi
        assertEquals("Cafe", result.ssid)
        assertNull(result.password)
        assertNull(result.security)
        assertFalse(result.hidden)
    }

    @Test
    fun `wifi without ssid falls back to text`() {
        assertTrue(QrContentParser.parse("WIFI:T:WPA;P:secret;;") is QrContent.Text)
    }

    @Test
    fun `mailto with subject and body is parsed`() {
        val result = QrContentParser.parse("mailto:a+b@example.com?subject=Hi%20there&body=Text")
        assertEquals(QrContent.Email("mailto:a+b@example.com?subject=Hi%20there&body=Text", "a+b@example.com", "Hi there", "Text"), result)
    }

    @Test
    fun `matmsg email is parsed`() {
        val result = QrContentParser.parse("MATMSG:TO:me@example.com;SUB:Hello;BODY:World;;") as QrContent.Email
        assertEquals("me@example.com", result.address)
        assertEquals("Hello", result.subject)
        assertEquals("World", result.body)
    }

    @Test
    fun `plain email address is recognised`() {
        assertTrue(QrContentParser.parse("someone@example.org") is QrContent.Email)
    }

    @Test
    fun `phone number is parsed`() {
        assertEquals("+380501234567", (QrContentParser.parse("tel:+380501234567") as QrContent.Phone).number)
    }

    @Test
    fun `smsto with message is parsed`() {
        val result = QrContentParser.parse("SMSTO:+380501234567:Hello: world") as QrContent.Sms
        assertEquals("+380501234567", result.number)
        assertEquals("Hello: world", result.message)
    }

    @Test
    fun `sms uri with body is parsed`() {
        val result = QrContentParser.parse("sms:12345?body=Hi%21") as QrContent.Sms
        assertEquals("12345", result.number)
        assertEquals("Hi!", result.message)
    }

    @Test
    fun `geo coordinates are parsed`() {
        val result = QrContentParser.parse("geo:50.4501,30.5234?q=Kyiv") as QrContent.Geo
        assertEquals(50.4501, result.latitude, 1e-9)
        assertEquals(30.5234, result.longitude, 1e-9)
    }

    @Test
    fun `out of range geo falls back to text`() {
        assertTrue(QrContentParser.parse("geo:120,30") is QrContent.Text)
    }

    @Test
    fun `vcard contact is parsed`() {
        val vcard = "BEGIN:VCARD\r\nVERSION:3.0\r\nN:Shevchenko;Taras\r\nTEL;TYPE=CELL:+380441234567\r\n" +
            "EMAIL:taras@example.com\r\nEND:VCARD"
        val result = QrContentParser.parse(vcard) as QrContent.Contact
        assertEquals("Taras Shevchenko", result.name)
        assertEquals("+380441234567", result.phone)
        assertEquals("taras@example.com", result.email)
    }

    @Test
    fun `vcard formatted name wins over structured name`() {
        val result = QrContentParser.parse("BEGIN:VCARD\nN:Doe;John\nFN:Dr. John Doe\nEND:VCARD") as QrContent.Contact
        assertEquals("Dr. John Doe", result.name)
    }

    @Test
    fun `mecard contact is parsed`() {
        val result = QrContentParser.parse("MECARD:N:Doe,John;TEL:12345;EMAIL:john@example.com;;") as QrContent.Contact
        assertEquals("John Doe", result.name)
        assertEquals("12345", result.phone)
        assertEquals("john@example.com", result.email)
    }

    @Test
    fun `arbitrary text stays text and keeps raw value`() {
        val raw = "  Привіт, світе!  "
        assertEquals(QrContent.Text(raw), QrContentParser.parse(raw))
    }
}
