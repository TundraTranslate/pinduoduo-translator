package ph.tundra.translate

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var language: TextView
    private lateinit var service: TextView

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val pad = (20 * resources.displayMetrics.density).toInt()
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }
        fun text(s: String, size: Float) = TextView(this).apply {
            text = s; textSize = size; setPadding(0, pad / 2, 0, pad / 4); page.addView(this)
        }
        fun button(s: String, action: () -> Unit) = Button(this).apply {
            text = s; isAllCaps = false; setOnClickListener { action() }; page.addView(this)
        }

        text("Tundra Translate", 26f)
        text("Shows English over the Chinese text in Pinduoduo.", 16f)

        text("Step 1: Language files", 18f)
        language = text("", 15f)
        button("Download again") { download() }

        text("Step 2: Turn on the translator", 18f)
        service = text("", 15f)
        button("Open Accessibility settings") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        text("If Android says \"Restricted setting\": open App info below, tap the three dots at the top right, choose \"Allow restricted settings\", then try again.", 14f)
        button("Open App info") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }

        text("Step 3: Shop", 18f)
        button("Open Pinduoduo") {
            val i = packageManager.getLaunchIntentForPackage("com.xunmeng.pinduoduo")
            if (i != null) startActivity(i) else service.text = "Pinduoduo is not installed on this phone."
        }
        text("Tap the round EN button to see the original Chinese. Drag it to move it. Check sizes, voltage and quantity before you pay, because translations can be wrong.", 14f)

        setContentView(ScrollView(this).apply { fitsSystemWindows = true; addView(page) })
        download()
    }

    override fun onResume() {
        super.onResume()
        val on = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            .orEmpty().contains("$packageName/")
        service.text = if (on) "Translator is ON." else "Translator is OFF. Find Tundra Translate in the list and turn it on."
    }

    private fun download(triesLeft: Int = 4) {
        language.text = "Downloading Chinese and English (about 60 MB)…"
        ChineseToEnglish.download()
            .addOnSuccessListener { language.text = "Language files are ready."; Log.i("TundraTranslate", "MODEL_READY") }
            .addOnFailureListener {
                Log.w("TundraTranslate", "Download failed, tries left: $triesLeft")
                if (triesLeft > 0) language.postDelayed({ if (!isDestroyed) download(triesLeft - 1) }, 4000)
                else language.text = "Download failed. Check your internet, then tap Download again."
            }
    }
}
