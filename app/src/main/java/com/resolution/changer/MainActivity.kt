package com.resolution.changer

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*
import rikka.shizuku.Shizuku
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val bg = Color.parseColor("#0E0F13")
    private val cardColor = Color.parseColor("#171A21")
    private val line = Color.parseColor("#262A33")
    private val gold = Color.parseColor("#D4AF37")
    private val soft = Color.parseColor("#9AA0AB")

    private val io = Executors.newSingleThreadExecutor()
    private val ui = Handler(Looper.getMainLooper())
    private var countdown: Runnable? = null

    private lateinit var status: TextView
    private lateinit var etW: EditText
    private lateinit var etH: EditText
    private lateinit var etD: EditText
    private lateinit var etMin: EditText
    private lateinit var keepBtn: Button

    private val permListener = Shizuku.OnRequestPermissionResultListener { _, result ->
        runOnUiThread {
            if (result == PackageManager.PERMISSION_GRANTED) toast("Izin Shizuku diberikan")
            else toast("Izin Shizuku ditolak")
            refresh()
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()

    private fun shape(fill: Int, r: Int, stroke: Int = 0) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(r).toFloat()
        if (stroke != 0) setStroke(dp(1), stroke)
    }

    private fun label(t: String, sp: Int, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = t
        setTextColor(color)
        textSize = sp.toFloat()
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun card(root: LinearLayout, title: String): LinearLayout {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(18))
            background = shape(cardColor, 20, line)
        }
        c.addView(label(title, 12, gold, true).apply { letterSpacing = 0.15f })
        root.addView(c, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
        return c
    }

    private fun button(parent: LinearLayout, t: String, filled: Boolean, f: () -> Unit): Button {
        val b = Button(this).apply {
            text = t
            isAllCaps = false
            textSize = 15f
            setTextColor(if (filled) Color.parseColor("#14161C") else gold)
            background = if (filled) shape(gold, 14) else shape(Color.TRANSPARENT, 14, gold)
            stateListAnimator = null
            setOnClickListener { f() }
        }
        parent.addView(b, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(10) })
        return b
    }

    private fun input(hint: String): EditText = EditText(this).apply {
        this.hint = hint
        setHintTextColor(soft)
        setTextColor(Color.WHITE)
        inputType = InputType.TYPE_CLASS_NUMBER
        background = shape(Color.parseColor("#0E0F13"), 12, line)
        setPadding(dp(14), dp(10), dp(14), dp(10))
    }

    private fun ready(): Boolean = try {
        Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (e: Throwable) { false }

    private fun ensure() {
        try {
            if (!Shizuku.pingBinder()) {
                toast("Shizuku belum aktif. Buka aplikasi Shizuku dan jalankan dulu")
            } else if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                Shizuku.requestPermission(1)
            }
        } catch (e: Throwable) {
            toast("Shizuku belum terpasang")
        }
    }

    private fun run(cmd: String): String {
        return try {
            val m = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java, Array<String>::class.java, String::class.java
            )
            m.isAccessible = true
            val p = m.invoke(null, arrayOf("sh", "-c", cmd), null, null) as Process
            val out = p.inputStream.bufferedReader().readText()
            val err = p.errorStream.bufferedReader().readText()
            p.waitFor()
            (out + err).trim()
        } catch (e: Throwable) {
            "Error: " + (e.cause?.message ?: e.message)
        }
    }

    private fun arm() {
        val min = etMin.text.toString().toIntOrNull() ?: 0
        if (min > 0) {
            val i = Intent(this, RevertService::class.java).setAction("ARM").putExtra("min", min)
            startForegroundService(i)
        } else {
            disarm()
        }
    }

    private fun disarm() {
        val i = Intent(this, RevertService::class.java).setAction("DISARM")
        startForegroundService(i)
    }

    private fun refresh() {
        if (!ready()) {
            status.text = "Shizuku belum aktif atau izin belum diberikan"
            return
        }
        io.execute {
            val s = run("wm size; wm density")
            ui.post { status.text = s }
        }
    }

    private fun cancelCountdown() {
        countdown?.let { ui.removeCallbacks(it) }
        countdown = null
        keepBtn.visibility = View.GONE
    }

    private fun startCountdown() {
        cancelCountdown()
        var left = 15
        keepBtn.visibility = View.VISIBLE
        val r = object : Runnable {
            override fun run() {
                if (left <= 0) {
                    keepBtn.visibility = View.GONE
                    countdown = null
                    resetAll()
                    return
                }
                keepBtn.text = "Pertahankan ($left)"
                left--
                ui.postDelayed(this, 1000)
            }
        }
        countdown = r
        ui.post(r)
    }

    private fun resetAll() {
        cancelCountdown()
        disarm()
        if (!ready()) { ensure(); return }
        io.execute {
            run("wm size reset; wm density reset")
            ui.post { refresh() }
        }
    }

    private fun applyValues(w: Int, h: Int, d: Int) {
        if (!ready()) { ensure(); return }
        if (w !in 320..8000 || h !in 320..8000 || d !in 80..800) {
            toast("Nilai di luar batas aman")
            return
        }
        io.execute {
            val r = run("wm size ${w}x${h}; wm density $d")
            ui.post {
                if (r.startsWith("Error")) {
                    toast(r)
                } else {
                    startCountdown()
                    arm()
                }
                refresh()
            }
        }
    }

    private fun applyManual() {
        val w = etW.text.toString().toIntOrNull()
        val h = etH.text.toString().toIntOrNull()
        val d = etD.text.toString().toIntOrNull()
        if (w == null || h == null || d == null) {
            toast("Isi lebar, tinggi, dan density")
            return
        }
        applyValues(w, h, d)
    }

    private fun scale(pct: Int) {
        if (!ready()) { ensure(); return }
        io.execute {
            val info = run("wm size; wm density")
            val m1 = Regex("Physical size: (\\d+)x(\\d+)").find(info)
            val m2 = Regex("Physical density: (\\d+)").find(info)
            if (m1 == null || m2 == null) {
                ui.post { toast("Gagal membaca ukuran asli layar") }
                return@execute
            }
            val w = (m1.groupValues[1].toInt() * pct / 100) / 2 * 2
            val h = (m1.groupValues[2].toInt() * pct / 100) / 2 * 2
            val d = m2.groupValues[1].toInt() * pct / 100
            ui.post { applyValues(w, h, d) }
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
        }
        try { Shizuku.addRequestPermissionResultListener(permListener) } catch (e: Throwable) {}

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(28), dp(20), dp(28))
        }
        root.addView(label("RESOLUTION", 22, gold, true).apply { letterSpacing = 0.2f })
        root.addView(label("Changer", 13, soft))

        val c1 = card(root, "STATUS")
        status = label("Memeriksa...", 13, Color.WHITE)
        c1.addView(status, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        button(c1, "Beri izin Shizuku", false) { ensure() }

        val c2 = card(root, "SKALA CEPAT")
        val row = LinearLayout(this)
        listOf(85, 75, 60).forEach { pct ->
            val bt = Button(this).apply {
                text = "$pct%"
                isAllCaps = false
                setTextColor(Color.parseColor("#14161C"))
                background = shape(gold, 14)
                stateListAnimator = null
                setOnClickListener { scale(pct) }
            }
            row.addView(bt, LinearLayout.LayoutParams(0, dp(46), 1f).apply { rightMargin = dp(8); topMargin = dp(10) })
        }
        c2.addView(row)
        c2.addView(label("Menurunkan resolusi dan density dengan rasio layar tetap.", 12, soft).apply {
            setPadding(0, dp(10), 0, 0)
        })

        val c3 = card(root, "MANUAL")
        etW = input("Lebar (px)")
        etH = input("Tinggi (px)")
        etD = input("Density (dpi)")
        listOf(etW, etH, etD).forEach {
            c3.addView(it, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        }
        button(c3, "Terapkan", true) { applyManual() }

        val c4 = card(root, "KEMBALI OTOMATIS")
        etMin = input("Menit (0 = mati)")
        etMin.setText("30")
        c4.addView(etMin, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        c4.addView(label("Resolusi kembali ke bawaan setelah waktu ini, atau saat aplikasi digeser dari daftar aplikasi terbaru. Isi 0 untuk mematikan.", 12, soft).apply {
            setPadding(0, dp(10), 0, 0)
        })

        keepBtn = button(root, "Pertahankan", true) {
            cancelCountdown()
            toast("Pengaturan dipertahankan")
        }
        keepBtn.visibility = View.GONE
        button(root, "Reset ke bawaan", false) { resetAll() }

        root.addView(label("Setelah Terapkan, ada hitung mundur 15 detik. Tekan Pertahankan kalau layar masih terbaca, kalau tidak resolusi kembali otomatis.", 12, soft).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, 0)
        })

        setContentView(ScrollView(this).apply {
            setBackgroundColor(bg)
            addView(root)
        })
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onDestroy() {
        try { Shizuku.removeRequestPermissionResultListener(permListener) } catch (e: Throwable) {}
        super.onDestroy()
    }
}
