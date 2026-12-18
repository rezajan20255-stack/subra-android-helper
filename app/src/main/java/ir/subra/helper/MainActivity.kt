package ir.subra.helper

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private var selectedMode = 18
    private val modeButtons = mutableMapOf<Int, Button>()

    private val screenCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val svcIntent = Intent(this, OverlayService::class.java).apply {
                putExtra(OverlayService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(OverlayService.EXTRA_RESULT_DATA, result.data)
                putExtra(OverlayService.EXTRA_MODE, selectedMode)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(svcIntent)
            } else {
                startService(svcIntent)
            }
            moveTaskToBack(true)
        } else {
            Toast.makeText(this, "مجوز ضبط صفحه تایید نشد", Toast.LENGTH_SHORT).show()
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun styledButton(label: String, bgHex: String, textHex: String = "#FFFFFF"): Button {
        return Button(this).apply {
            text = label
            textSize = 15f
            setTextColor(Color.parseColor(textHex))
            isAllCaps = false
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                cornerRadius = dp(10).toFloat()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Color.parseColor("#1E1E2E"))
            setPadding(dp(24), dp(48), dp(24), dp(24))
        }

        val title = TextView(this).apply {
            text = "دستیار بازی تصاویر سوبرا"
            textSize = 22f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        root.addView(title)

        val subtitle = TextView(this).apply {
            text = "نوع جدول را انتخاب کنید و پنجره شناور را فعال کنید"
            textSize = 13f
            setTextColor(Color.parseColor("#A6ADC8"))
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(24))
        }
        root.addView(subtitle)

        // Mode buttons
        val modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(24))
        }

        for (mode in listOf(18, 24, 30)) {
            val btn = styledButton("$mode تایی", "#313244", "#CDD6F4").apply {
                setOnClickListener { updateMode(mode) }
            }
            modeButtons[mode] = btn
            modeRow.addView(btn, LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            ).apply {
                marginStart = dp(5)
                marginEnd = dp(5)
            })
        }
        root.addView(modeRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        val permBtn = styledButton("۱. دسترسی نمایش روی برنامه‌ها", "#2196F3").apply {
            setOnClickListener {
                if (Settings.canDrawOverlays(this@MainActivity)) {
                    Toast.makeText(this@MainActivity, "دسترسی قبلاً فعال شده است", Toast.LENGTH_SHORT).show()
                } else {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                    startActivity(intent)
                }
            }
        }
        root.addView(permBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(12) })

        val startBtn = styledButton("۲. شروع دستیار شناور", "#4CAF50").apply {
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    Toast.makeText(this@MainActivity, "ابتدا دسترسی نمایش روی برنامه‌ها را فعال کنید", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                screenCaptureLauncher.launch(mpm.createScreenCaptureIntent())
            }
        }
        root.addView(startBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(12) })

        val stopBtn = styledButton("توقف دستیار", "#E53935").apply {
            setOnClickListener {
                stopService(Intent(this@MainActivity, OverlayService::class.java))
                Toast.makeText(this@MainActivity, "دستیار متوقف شد", Toast.LENGTH_SHORT).show()
            }
        }
        root.addView(stopBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(24) })

        val help = TextView(this).apply {
            text = """
                راهنما:
                ۱) دسترسی نمایش روی برنامه‌ها را فعال کنید.
                ۲) روی «شروع دستیار شناور» بزنید و ضبط صفحه را تایید کنید.
                ۳) وارد بازی سوبرا شوید، در پنجره شناور روی «کادر» بزنید و انگشتتان را از بالا-چپ تا پایین-راست جدول کارت‌ها بکشید.
                ۴) وقتی کارت‌ها بسته‌اند «شروع» را بزنید. پنجره را می‌توانید از نوار بالایی به قسمت خالی بالای صفحه بکشید.
            """.trimIndent()
            textSize = 13f
            setTextColor(Color.parseColor("#CDD6F4"))
            setLineSpacing(dp(4).toFloat(), 1f)
        }
        root.addView(help)

        setContentView(root)
        updateMode(18)
    }

    private fun updateMode(mode: Int) {
        selectedMode = mode
        for ((m, btn) in modeButtons) {
            val gd = btn.background as GradientDrawable
            if (m == mode) {
                gd.setColor(Color.parseColor("#00BCD4"))
                btn.setTextColor(Color.parseColor("#11111B"))
            } else {
                gd.setColor(Color.parseColor("#313244"))
                btn.setTextColor(Color.parseColor("#CDD6F4"))
            }
        }
    }
}
