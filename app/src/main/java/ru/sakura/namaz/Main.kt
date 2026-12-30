package ru.sakura.namaz
import android.app.*
import android.content.*
import android.graphics.drawable.GradientDrawable
import android.media.RingtoneManager
import android.net.Uri
import android.os.*
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.provider.OpenableColumns
import android.view.*
import android.widget.*
import java.io.File

class Main : Activity() {
    private var prayer = 0
    private var tab = 0
    private lateinit var p: IntArray
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(b: Bundle?) {
        p = palette()
        setTheme(if (p[6] == 1) android.R.style.Theme_Material_NoActionBar else android.R.style.Theme_Material_Light_NoActionBar)
        super.onCreate(b)
        prayer = b?.getInt("p") ?: 0
        tab = b?.getInt("tab") ?: 0
        if (b == null && Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 0)
    }
    override fun onSaveInstanceState(b: Bundle) { super.onSaveInstanceState(b); b.putInt("p", prayer); b.putInt("tab", tab) }
    override fun onResume() { super.onResume(); draw() }
    override fun onRequestPermissionsResult(r: Int, p: Array<String>, g: IntArray) { refresh() }

    private fun text(s: CharSequence, size: Float, c: Int = p[3]) = TextView(this).apply { text = s; textSize = size; setTextColor(c) }
    private fun round(c: Int) = GradientDrawable().apply { cornerRadius = dp(20).toFloat(); setColor(c) }

    private fun draw() {
        refresh()
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(20), dp(20), dp(20)) }
        fun row(title: String, sub: String?, right: String, hi: Boolean, click: () -> Unit) {
            val left = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(text(title, 18f))
                if (sub != null) addView(text(sub, 13f, p[3] and 0x00FFFFFF or (0x99 shl 24)))
            }
            val r = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(72)
                setPadding(dp(20), dp(12), dp(20), dp(12))
                background = round(if (hi) p[2] else p[1])
                setOnClickListener { click() }
                addView(left, LinearLayout.LayoutParams(0, -2, 1f))
                addView(text(right, 18f, p[4]))
                alpha = 0f; translationY = dp(12).toFloat()
                animate().alpha(1f).translationY(0f).setStartDelay(list.childCount * 50L).setDuration(350)
            }
            list.addView(r, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        }
        fun header(title: CharSequence, sub: String) {
            list.addView(text(title, 30f, p[4]))
            list.addView(text(sub, 14f), LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(4); bottomMargin = dp(8) })
        }
        if (tab == 0) {
            val n = next()
            val title = SpannableString("✿ ${NAMES[n.i]} ${n.times[n.i]}")
            title.setSpan(ForegroundColorSpan(p[5]), 0, 1, 0)
            header(title, "Хасавюрт · следующий намаз")
            NAMES.forEachIndexed { i, name ->
                val md = mode(i)
                val label = when { md == "off" -> "выкл"; md == "vib" -> "вибро"; md.startsWith("a:") -> "азан"; else -> "звук" }
                row(name, label, n.times[i], i == n.i) { prayer = i; choose() }
            }
        } else {
            header("Оформление", "Цвет и режим")
            val chosen = prefs().getInt("color", 0)
            listOf("Сакура", "Синяя", "Белая", "Чёрная", "Фиолетовая").forEachIndexed { i, name ->
                row(name, null, if (i == chosen) "✓" else "", i == chosen) { prefs().edit().putInt("color", i).apply(); recreate() }
            }
            val t = prefs().getInt("theme", 0)
            if (chosen != 2 && chosen != 3) row("Режим", null, listOf("как в системе", "светлый", "тёмный")[t], false) {
                prefs().edit().putInt("theme", (t + 1) % 3).apply(); recreate()
            }
        }
        val bar = LinearLayout(this).apply { setPadding(dp(20), dp(8), dp(20), dp(20)) }
        listOf("Намазы", "Оформление").forEachIndexed { i, name ->
            val button = text(name, 15f, if (i == tab) p[4] else p[3]).apply {
                gravity = Gravity.CENTER
                background = round(if (i == tab) p[2] else p[1])
                setOnClickListener { if (tab != i) { tab = i; draw() } }
            }
            bar.addView(button, LinearLayout.LayoutParams(0, dp(52), 1f).apply { if (i == 1) leftMargin = dp(12) })
        }
        window.statusBarColor = p[0]
        window.navigationBarColor = p[0]
        window.decorView.systemUiVisibility = if (p[6] == 1) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(p[0]); fitsSystemWindows = true }
        page.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f))
        page.addView(bar)
        setContentView(page)
    }

    private fun save(m: String) { prefs().edit().putString("m$prayer", m).apply(); draw() }
    private fun adhans() = filesDir.list()!!.filter { it.startsWith("adhan_") }

    private fun choose() {
        val files = adhans()
        val items = listOf("Выключить", "Только вибрация", "Звук уведомления…") + files.map { "♪ " + it.drop(6) } + "+ Добавить свой азан" + "Удалить азан…"
        AlertDialog.Builder(this).setTitle(NAMES[prayer]).setItems(items.toTypedArray()) { _, k ->
            when {
                k == 0 -> save("off")
                k == 1 -> save("vib")
                k == 2 -> startActivityForResult(Intent(RingtoneManager.ACTION_RINGTONE_PICKER).putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION).putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false), 1)
                k < 3 + files.size -> save("a:" + files[k - 3])
                k == 3 + files.size -> startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"), 2)
                else -> remove()
            }
        }.show()
    }
    private fun remove() {
        val files = adhans()
        AlertDialog.Builder(this).setTitle("Удалить").setItems(files.map { it.drop(6) }.toTypedArray()) { _, k ->
            File(filesDir, files[k]).delete()
            for (i in 0..4) if (mode(i) == "a:" + files[k]) prefs().edit().remove("m$i").apply()
            draw()
        }.show()
    }
    override fun onActivityResult(req: Int, res: Int, d: Intent?) {
        if (res != RESULT_OK || d == null) return
        if (req == 1) {
            @Suppress("DEPRECATION")
            d.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)?.let { save(it.toString()) }
        } else d.data?.let { uri ->
            var name = "азан"
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) name = it.getString(0) }
            val file = "adhan_" + name.replace('/', '_')
            contentResolver.openInputStream(uri)?.use { input -> File(filesDir, file).outputStream().use { input.copyTo(it) } }
            save("a:$file")
        }
    }
}
