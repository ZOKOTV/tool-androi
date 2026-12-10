package com.example.debloat

import android.app.Activity
import android.app.AlertDialog
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import kotlin.concurrent.thread

class MainActivity : Activity() {

    data class App(val pkg: String, val label: String, val installed: Boolean, val info: ApplicationInfo)

    private val protectedPkgs = listOf(
        "android", "com.android.systemui", "com.android.phone", "com.android.settings",
        "com.android.providers.", "com.android.inputmethod", "com.android.launcher",
        "com.android.packageinstaller", "com.android.shell", "com.android.bluetooth",
        "com.android.server.telecom", "com.android.vending", "com.google.android.gms",
        "com.google.android.gsf", "com.android.keychain", "com.android.certinstaller",
        "com.example.debloat"
    )

    private var all = listOf<App>()
    private var shown = listOf<App>()
    private val checked = mutableSetOf<String>()
    private val iconCache = HashMap<String, Drawable?>()
    private lateinit var status: TextView
    private lateinit var adapter: BaseAdapter
    private var rooted = false

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun isProtected(p: String) =
        p == "android" || protectedPkgs.any { it != "android" && p.startsWith(it) }

    // ---- chạy lệnh root ----
    private fun su(cmd: String): Pair<Int, String> = try {
        val pr = ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start()
        val out = pr.inputStream.bufferedReader().readText().trim()
        pr.waitFor() to out
    } catch (e: Exception) { -1 to (e.message ?: "lỗi") }

    private fun buildRow(): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        val cb = CheckBox(this).apply { isClickable = false; isFocusable = false }
        val iv = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply {
                marginStart = dp(4); marginEnd = dp(12)
            }
        }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val name = TextView(this).apply { textSize = 16f; setTypeface(null, Typeface.BOLD) }
        val pk = TextView(this).apply { textSize = 12f; setTextColor(Color.GRAY) }
        col.addView(name); col.addView(pk)
        row.addView(cb)
        row.addView(iv)
        row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        return row
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 24, 24, 24) }

        status = TextView(this).apply { text = "Đang kiểm tra root..." }
        val search = EditText(this).apply { hint = "Tìm app hệ thống..."; setSingleLine() }
        val list = ListView(this)
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val btnRemove = Button(this).apply { text = "Gỡ" }
        val btnRestore = Button(this).apply { text = "Khôi phục" }
        val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        bar.addView(btnRemove, lp); bar.addView(btnRestore, lp)

        root.addView(status)
        root.addView(search)
        root.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(bar)
        setContentView(root)

        adapter = object : BaseAdapter() {
            override fun getCount() = shown.size
            override fun getItem(i: Int) = shown[i]
            override fun getItemId(i: Int) = i.toLong()
            override fun getView(i: Int, v: View?, p: ViewGroup?): View {
                val a = shown[i]
                val row = (v as? LinearLayout) ?: buildRow()
                val cb = row.getChildAt(0) as CheckBox
                val iv = row.getChildAt(1) as ImageView
                val col = row.getChildAt(2) as LinearLayout
                val name = col.getChildAt(0) as TextView
                val pk = col.getChildAt(1) as TextView

                val icon = iconCache.getOrPut(a.pkg) {
                    try { a.info.loadIcon(packageManager) } catch (e: Exception) { null }
                }
                iv.setImageDrawable(icon)

                val tag = when {
                    isProtected(a.pkg) -> "  [BẢO VỆ]"
                    !a.installed -> "  [ĐÃ GỠ]"
                    else -> ""
                }
                name.text = a.label + tag
                pk.text = a.pkg
                cb.isChecked = a.pkg in checked
                row.alpha = if (isProtected(a.pkg) || !a.installed) 0.55f else 1f
                return row
            }
        }
        list.adapter = adapter
        list.setOnItemClickListener { _, _, i, _ ->
            val p = shown[i].pkg
            if (isProtected(p)) { toast("Gói hệ thống quan trọng, không thể chọn"); return@setOnItemClickListener }
            if (!checked.add(p)) checked.remove(p)
            adapter.notifyDataSetChanged()
        }
        search.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { applyFilter(s.toString()) }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        btnRemove.setOnClickListener { act(remove = true) }
        btnRestore.setOnClickListener { act(remove = false) }

        // Hiện danh sách (kèm icon, tên) ngay, không cần root để xem
        thread { loadApps() }
        thread {
            val (code, out) = su("id")
            rooted = code == 0 && out.contains("uid=0")
            runOnUiThread {
                status.text = if (rooted) "Root: CÓ  |  Chạm để chọn app rồi bấm Gỡ"
                else "Máy chưa root / chưa cấp quyền root. Xem được danh sách nhưng chưa gỡ được."
            }
        }
    }

    private fun loadApps() {
        val pm = packageManager
        // 0x2000 = MATCH_UNINSTALLED_PACKAGES: lấy cả app đã gỡ cho user để còn khôi phục
        val apps = pm.getInstalledApplications(0x2000)
            .filter { it.flags and ApplicationInfo.FLAG_SYSTEM != 0 }
            .map {
                App(it.packageName, it.loadLabel(pm).toString(), it.flags and (1 shl 23) != 0, it)
            }
            .sortedBy { it.label.lowercase() }
        runOnUiThread { all = apps; applyFilter("") }
    }

    private fun applyFilter(q: String) {
        val k = q.trim().lowercase()
        shown = all.filter { k.isEmpty() || it.pkg.lowercase().contains(k) || it.label.lowercase().contains(k) }
        adapter.notifyDataSetChanged()
    }

    private fun act(remove: Boolean) {
        if (!rooted) { toast("Cần root"); return }
        val targets = checked.filter { !isProtected(it) }
        if (targets.isEmpty()) { toast("Chưa chọn app nào"); return }
        val names = targets.map { p -> all.firstOrNull { it.pkg == p }?.label ?: p }
        AlertDialog.Builder(this)
            .setTitle(if (remove) "Gỡ ${targets.size} app?" else "Khôi phục ${targets.size} app?")
            .setMessage(names.joinToString("\n"))
            .setPositiveButton("OK") { _, _ ->
                thread {
                    val sb = StringBuilder()
                    for (p in targets) {
                        val cmd = if (remove) "pm uninstall -k --user 0 $p" else "pm install-existing $p"
                        val (_, out) = su(cmd)
                        sb.append(p).append(": ").append(out).append("\n")
                    }
                    checked.clear()
                    loadApps()
                    runOnUiThread {
                        AlertDialog.Builder(this).setTitle("Kết quả").setMessage(sb.toString())
                            .setPositiveButton("Đóng", null).show()
                    }
                }
            }
            .setNegativeButton("Hủy", null).show()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
