package com.example.qrscanner

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import timber.log.Timber

class MainActivity : AppCompatActivity() {

    private lateinit var tvType: TextView
    private lateinit var tvResult: TextView
    private lateinit var btnCopy: Button
    private lateinit var btnAction: Button

    /** Last scan result; survives rotation and language switches via [onSaveInstanceState]. */
    private var content: QrContent? = null

    private val barcodeLauncher = registerForActivityResult(ScanContract()) { result ->
        val contents = result.contents
        if (contents == null) {
            Timber.w("QR scan was cancelled by user")
            Toast.makeText(this, R.string.scan_cancelled, Toast.LENGTH_SHORT).show()
        } else {
            val parsed = QrContentParser.parse(contents)
            // Contents are not logged: they may hold private data such as Wi-Fi passwords.
            Timber.i("QR code scanned: type=%s, length=%d", parsed.javaClass.simpleName, contents.length)
            showContent(parsed)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        Timber.d("MainActivity created (restored=%b)", savedInstanceState != null)

        tvType = findViewById(R.id.tvType)
        tvResult = findViewById(R.id.tvResult)
        btnCopy = findViewById(R.id.btnCopy)
        btnAction = findViewById(R.id.btnAction)

        findViewById<Button>(R.id.btnScan).setOnClickListener { startQrScanner() }
        findViewById<Button>(R.id.btnLangUk).setOnClickListener { changeLanguage("uk") }
        findViewById<Button>(R.id.btnLangEn).setOnClickListener { changeLanguage("en") }

        btnCopy.setOnClickListener {
            content?.let { copyToClipboard(it.raw) }
        }
        btnAction.setOnClickListener {
            content?.let { performAction(it) }
        }

        savedInstanceState?.getString(KEY_RAW_CONTENT)?.let { raw ->
            Timber.d("Restoring previous scan result")
            showContent(QrContentParser.parse(raw))
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        content?.let { outState.putString(KEY_RAW_CONTENT, it.raw) }
    }

    private fun startQrScanner() {
        Timber.d("Launching QR scanner camera")
        val options = ScanOptions().apply {
            setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            setPrompt(getString(R.string.scan_prompt))
            setCameraId(0)
            setBeepEnabled(true)
            setOrientationLocked(false)
        }
        barcodeLauncher.launch(options)
    }

    private fun showContent(content: QrContent) {
        this.content = content
        tvType.setText(typeLabel(content))
        tvType.visibility = View.VISIBLE
        tvResult.text = describe(content)
        btnCopy.isEnabled = true

        val action = actionLabel(content)
        if (action != null) {
            btnAction.setText(action)
            btnAction.visibility = View.VISIBLE
        } else {
            btnAction.visibility = View.GONE
        }
    }

    @StringRes
    private fun typeLabel(content: QrContent): Int = when (content) {
        is QrContent.Url -> R.string.type_url
        is QrContent.Email -> R.string.type_email
        is QrContent.Phone -> R.string.type_phone
        is QrContent.Sms -> R.string.type_sms
        is QrContent.Wifi -> R.string.type_wifi
        is QrContent.Geo -> R.string.type_geo
        is QrContent.Contact -> R.string.type_contact
        is QrContent.Text -> R.string.type_text
    }

    /** Human-readable, localised view of the decoded data. */
    private fun describe(content: QrContent): String = when (content) {
        is QrContent.Url -> content.url
        is QrContent.Phone -> content.number
        is QrContent.Text -> content.raw
        is QrContent.Email -> lines(
            getString(R.string.field_to, content.address),
            content.subject?.let { getString(R.string.field_subject, it) },
            content.body?.let { getString(R.string.field_message, it) },
        )
        is QrContent.Sms -> lines(
            getString(R.string.field_to, content.number),
            content.message?.let { getString(R.string.field_message, it) },
        )
        is QrContent.Wifi -> lines(
            getString(R.string.field_network, content.ssid),
            content.password?.let { getString(R.string.field_password, it) },
            content.security?.let { getString(R.string.field_security, it) }
                ?: getString(R.string.field_security_none),
            if (content.hidden) getString(R.string.field_hidden) else null,
        )
        is QrContent.Geo -> getString(
            R.string.field_coordinates,
            content.latitude.toString(),
            content.longitude.toString(),
        )
        is QrContent.Contact -> lines(
            content.name?.let { getString(R.string.field_name, it) },
            content.phone?.let { getString(R.string.field_phone, it) },
            content.email?.let { getString(R.string.field_email, it) },
        ).ifEmpty { content.raw }
    }

    private fun lines(vararg parts: String?): String = parts.filterNotNull().joinToString("\n")

    @StringRes
    private fun actionLabel(content: QrContent): Int? = when (content) {
        is QrContent.Url -> R.string.action_open_link
        is QrContent.Email -> R.string.action_send_email
        is QrContent.Phone -> R.string.action_call
        is QrContent.Sms -> R.string.action_send_sms
        is QrContent.Wifi ->
            if (content.password != null) R.string.action_copy_password else R.string.action_wifi_settings
        is QrContent.Geo -> R.string.action_show_map
        is QrContent.Contact -> R.string.action_add_contact
        is QrContent.Text -> null
    }

    private fun performAction(content: QrContent) {
        val intent = when (content) {
            is QrContent.Url -> Intent(Intent.ACTION_VIEW, Uri.parse(content.url))
            is QrContent.Email -> Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
                putExtra(Intent.EXTRA_EMAIL, arrayOf(content.address))
                content.subject?.let { putExtra(Intent.EXTRA_SUBJECT, it) }
                content.body?.let { putExtra(Intent.EXTRA_TEXT, it) }
            }
            is QrContent.Phone -> Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", content.number, null))
            is QrContent.Sms -> Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", content.number, null)).apply {
                content.message?.let { putExtra("sms_body", it) }
            }
            is QrContent.Wifi -> {
                val password = content.password
                if (password != null) {
                    copyToClipboard(password)
                    return
                }
                Intent(Settings.ACTION_WIFI_SETTINGS)
            }
            is QrContent.Geo -> {
                val coordinates = "${content.latitude},${content.longitude}"
                Intent(Intent.ACTION_VIEW, Uri.parse("geo:$coordinates?q=$coordinates"))
            }
            is QrContent.Contact -> Intent(ContactsContract.Intents.Insert.ACTION).apply {
                type = ContactsContract.RawContacts.CONTENT_TYPE
                content.name?.let { putExtra(ContactsContract.Intents.Insert.NAME, it) }
                content.phone?.let { putExtra(ContactsContract.Intents.Insert.PHONE, it) }
                content.email?.let { putExtra(ContactsContract.Intents.Insert.EMAIL, it) }
            }
            is QrContent.Text -> return
        }

        try {
            Timber.i("Starting action for %s", content.javaClass.simpleName)
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Timber.e(e, "No activity can handle action for %s", content.javaClass.simpleName)
            Toast.makeText(this, R.string.error_no_app, Toast.LENGTH_SHORT).show()
        }
    }

    private fun copyToClipboard(text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.clipboard_label), text))
        Timber.d("Copied %d characters to clipboard", text.length)
        Toast.makeText(this, R.string.copied_toast, Toast.LENGTH_SHORT).show()
    }

    private fun changeLanguage(languageCode: String) {
        Timber.i("Switching app language to: %s", languageCode)
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(languageCode))
    }

    private companion object {
        const val KEY_RAW_CONTENT = "raw_content"
    }
}
