package com.example.qrscanner

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Patterns
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import timber.log.Timber

class MainActivity : AppCompatActivity() {

    private lateinit var tvResult: TextView
    private lateinit var btnCopy: Button
    private lateinit var btnOpenLink: Button
    private var lastScannedText: String = ""

    private val barcodeLauncher = registerForActivityResult(ScanContract()) { result ->
        if (result.contents == null) {
            Timber.w("QR scan was cancelled by user")
            Toast.makeText(this, getString(R.string.scan_cancelled), Toast.LENGTH_SHORT).show()
        } else {
            lastScannedText = result.contents
            Timber.i("QR code scanned successfully: %s", lastScannedText)
            displayResult(lastScannedText)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        Timber.d("MainActivity created")

        tvResult = findViewById(R.id.tvResult)
        btnCopy = findViewById(R.id.btnCopy)
        btnOpenLink = findViewById(R.id.btnOpenLink)

        findViewById<Button>(R.id.btnScan).setOnClickListener {
            startQrScanner()
        }

        findViewById<Button>(R.id.btnLangUk).setOnClickListener {
            changeLanguage("uk")
        }

        findViewById<Button>(R.id.btnLangEn).setOnClickListener {
            changeLanguage("en")
        }

        btnCopy.setOnClickListener {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("QR Result", lastScannedText))
            Timber.d("Copied scanned text to clipboard")
            Toast.makeText(this, getString(R.string.copied_toast), Toast.LENGTH_SHORT).show()
        }

        btnOpenLink.setOnClickListener {
            Timber.i("Opening URL in browser: %s", lastScannedText)
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(lastScannedText)))
        }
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

    private fun displayResult(text: String) {
        tvResult.text = text
        btnCopy.isEnabled = true

        if (Patterns.WEB_URL.matcher(text).matches()) {
            btnOpenLink.visibility = View.VISIBLE
            Timber.d("Detected valid URL in QR code")
        } else {
            btnOpenLink.visibility = View.GONE
        }
    }

    private fun changeLanguage(languageCode: String) {
        Timber.i("Switching app language to: %s", languageCode)
        val appLocale = LocaleListCompat.forLanguageTags(languageCode)
        AppCompatDelegate.setApplicationLocales(appLocale)
    }
}