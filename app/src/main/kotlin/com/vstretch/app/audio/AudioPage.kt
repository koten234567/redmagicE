package com.vstretch.app.audio

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.vstretch.app.R
import com.vstretch.app.SurfaceDrawable
import com.vstretch.app.Ui
import com.vstretch.app.motion.ExpandablePanel
import com.vstretch.app.motion.GlowCard
import com.vstretch.app.motion.Haptics
import com.vstretch.app.motion.LinkState
import com.vstretch.app.motion.MotionPresets
import com.vstretch.app.motion.PulseDot
import com.vstretch.app.motion.SelectionMotion
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Trang "Âm thanh" của StretchX — chỉ dựng giao diện từ [AudioStudio.s]; mọi thao tác gọi hàm của AudioStudio.
 * Dùng lại GlowCard / ActionButton / ExpandablePanel / PulseDot / SelectionMotion / Haptics / token màu của 2.9.0.
 */
class AudioPage(private val a: Activity, private val toast: (String) -> Unit) {
    private val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
    private val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
    private val st get() = AudioStudio.s
    private val clock = SimpleDateFormat("HH:mm:ss", Locale.US)

    private fun dp(v: Int) = Ui.dp(a, v)

    fun cards(): List<View> {
        AudioStudio.init(a)
        return listOf(statusCard(), controlCard(), eqCard(), presetCard(), diagCard())
    }

    // ------------------------------------------------------------------ khối dựng chung

    private fun card(title: String, vararg views: View) = GlowCard(a).apply {
        orientation = LinearLayout.VERTICAL
        background = Ui.panel(context)
        setPadding(dp(18), dp(16), dp(18), dp(16))
        layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(dp(5), dp(5), dp(5), dp(5)) }
        addView(Ui.title(context, title))
        views.forEach { addView(it) }
    }

    private fun row(vararg v: View) = LinearLayout(a).apply {
        orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, 0)
        v.forEach { addView(it, LinearLayout.LayoutParams(0, WRAP, 1f).apply { setMargins(dp(3), 0, dp(3), 0) }) }
    }

    private fun note(s: String, color: Int = Ui.MUTED) =
        Ui.tv(a, s, 12f, color).apply { setPadding(0, dp(8), 0, 0) }

    private fun badge(text: String, color: Int) = Ui.tv(a, text, 10f, color, true).apply {
        letterSpacing = 0.08f
        setPadding(dp(8), dp(3), dp(8), dp(3))
        background = SurfaceDrawable(0x1FFFFFFF, color and 0x00FFFFFF or 0x66000000, dp(1).toFloat(), dp(8).toFloat())
    }

    private fun tile(label: String, value: String, color: Int, trailing: View? = null): View {
        val r = dp(12).toFloat()
        return LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = SurfaceDrawable(Ui.SURFACE_HI, Ui.LINE, dp(1).toFloat(), r)
            addView(Ui.tv(a, label, 10f, Ui.DIM, true).apply { letterSpacing = 0.1f })
            val line = LinearLayout(a).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                if (trailing != null) addView(trailing, LinearLayout.LayoutParams(dp(24), dp(24)))
                addView(Ui.tv(a, value, 14f, color, true).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END })
            }
            addView(line, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(4) })
        }
    }

    private fun grid(tiles: List<View>): View = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        tiles.chunked(2).forEach { pair ->
            addView(LinearLayout(a).apply {
                orientation = LinearLayout.HORIZONTAL
                pair.forEach { t -> addView(t, LinearLayout.LayoutParams(0, WRAP, 1f).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) }) }
                if (pair.size == 1) addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
            }, LinearLayout.LayoutParams(MATCH, WRAP))
        }
    }

    private class Look(val label: String, val color: Int, val glyph: String, val dot: LinkState)

    private fun linkLook(k: LinkKind) = when (k) {
        LinkKind.CONNECTED -> Look("Đã kết nối", Ui.OK, "●", LinkState.CONNECTED)
        LinkKind.LOADING -> Look("Đang kiểm tra…", Ui.PINK, "◌", LinkState.CONNECTING)
        LinkKind.DISCONNECTED -> Look("Chưa cài DTS", Ui.DIM, "○", LinkState.DISCONNECTED)
        LinkKind.UNSUPPORTED -> Look("Không hỗ trợ", Ui.WARN, "✕", LinkState.DISCONNECTED)
        LinkKind.DENIED -> Look("Bị từ chối quyền", Ui.ERR, "✕", LinkState.ERROR)
        LinkKind.ERROR -> Look("Lỗi / không phản hồi", Ui.ERR, "!", LinkState.ERROR)
        LinkKind.UNKNOWN -> Look("Chưa kiểm tra", Ui.MUTED, "○", LinkState.DISCONNECTED)
    }

    private fun at(ms: Long) = if (ms <= 0L) "—" else clock.format(Date(ms))

    // ------------------------------------------------------------------ 1. Trạng thái

    private fun statusCard(): View {
        val s = st
        val c = card("Trạng thái âm thanh")
        if (s.loading && s.dtsAt == 0L && s.route == null) {
            repeat(3) { c.addView(Ui.skeleton(a, 0, 52)) }
            c.addView(note("Đang kiểm tra DTS…"))
            return c
        }
        val look = linkLook(s.link)
        val dot = PulseDot(a).apply { setState(look.dot) }
        val dts = when {
            s.dts == true -> "● BẬT" to Ui.OK
            s.dts == false -> "○ TẮT" to Ui.MUTED
            s.link == LinkKind.CONNECTED -> "? Không đọc được" to Ui.WARN
            else -> "— Chưa có dữ liệu" to Ui.DIM
        }
        val eq = if (s.eqStatus == ApiStatus.VERIFIED) "Sẵn sàng" to Ui.OK else "Preview only" to Ui.WARN
        val ctl = when {
            s.link != LinkKind.CONNECTED -> "Không khả dụng" to Ui.DIM
            s.control == ControlCap.VERIFIED -> "Đã xác minh" to Ui.OK
            s.control == ControlCap.READ_ONLY -> "Read-only" to Ui.WARN
            s.control == ControlCap.BLOCKED -> "Bị chặn" to Ui.ERR
            else -> "Chưa xác minh" to Ui.MUTED
        }
        c.addView(grid(listOf(
            tile("DTS", dts.first, dts.second),
            tile("KẾT NỐI SDK", look.label, look.color, dot),
            tile("ÂM THANH RA", s.route ?: "—", if (s.route != null) Ui.TEXT else Ui.DIM),
            tile("EQUALIZER", eq.first, eq.second),
            tile("ĐIỀU KHIỂN", ctl.first, ctl.second),
            tile("SDK DTS", s.sdkVersion ?: "—", if (s.sdkVersion != null) Ui.TEXT else Ui.DIM)
        )))
        c.addView(note("${look.glyph} ${s.linkDetail}", look.color))
        c.addView(row(Ui.actionBtn(a, "Làm mới", Ui.GRAY, "audio_refresh") { done -> AudioStudio.refresh(a) { ok -> done(ok) } }))
        return c
    }

    // ------------------------------------------------------------------ 2. Điều khiển DTS

    private fun controlCard(): View {
        val s = st
        val c = card("Điều khiển DTS")
        if (s.link != LinkKind.CONNECTED) {
            c.addView(Ui.emptyState(a, "Chưa đọc được DTS — ${s.linkDetail}", "Thử lại") { AudioStudio.refresh(a) })
            return c
        }
        val sub = "Đọc lúc ${at(s.dtsAt)}"
        when {
            s.dts == null -> c.addView(note("DTS có phản hồi nhưng không đọc được trạng thái bật/tắt nên chỉ hiển thị Read-only.", Ui.WARN))
            AudioStudio.canControl() -> c.addView(Ui.switchRow(a, "DTS", sub, s.dts == true) { confirmToggle(s.dts != true) })
            else -> {
                val line = LinearLayout(a).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    addView(Ui.tv(a, "DTS: ${if (s.dts == true) "BẬT" else "TẮT"}", 15f, Ui.TEXT, true), LinearLayout.LayoutParams(0, WRAP, 1f))
                    addView(badge(if (s.control == ControlCap.BLOCKED) "BỊ CHẶN" else "READ-ONLY", if (s.control == ControlCap.BLOCKED) Ui.ERR else Ui.WARN))
                }
                c.addView(line)
                c.addView(note(sub, Ui.DIM))
            }
        }
        if (s.busyControl) {
            c.addView(Ui.skeleton(a, 0, 12))
            c.addView(note("Đang gửi lệnh và đọc lại trạng thái để xác nhận…", Ui.PINK))
        } else if (s.controlDetail.isNotBlank()) {
            val color = when (s.control) { ControlCap.VERIFIED -> Ui.OK; ControlCap.READ_ONLY -> Ui.WARN; ControlCap.BLOCKED -> Ui.ERR; else -> Ui.MUTED }
            c.addView(note(s.controlDetail, color))
        } else {
            c.addView(note("Khả năng điều khiển CHƯA xác minh: lần bật/tắt đầu tiên sẽ gửi lệnh rồi đọc lại để kiểm chứng."))
        }
        val actions = ArrayList<View>()
        actions.add(Ui.actionBtn(a, "Làm mới", Ui.GRAY, "audio_ctrl_refresh") { done -> AudioStudio.refresh(a) { ok -> done(ok) } })
        if (s.control == ControlCap.READ_ONLY || s.control == ControlCap.BLOCKED) {
            actions.add(Ui.btn(a, "Xác minh lại", Ui.GRAY) { AudioStudio.resetControlVerification(a); toast("Đã đặt lại: lần điều khiển tới sẽ được kiểm chứng lại") })
        }
        c.addView(row(*actions.toTypedArray()))
        val raw = Ui.tv(a, s.lastRaw.ifBlank { "Chưa có phản hồi nào từ DTS." }, 11f, Ui.MUTED).apply {
            typeface = android.graphics.Typeface.MONOSPACE; setTextIsSelectable(true); setPadding(0, dp(4), 0, dp(4))
        }
        c.addView(ExpandablePanel(a, "PHẢN HỒI TỪ HỆ THỐNG", "audio_raw", raw))
        return c
    }

    private fun confirmToggle(enable: Boolean) {
        AlertDialog.Builder(a, R.style.StretchX_Dialog)
            .setTitle(if (enable) "Bật DTS?" else "Tắt DTS?")
            .setMessage("StretchX sẽ gửi lệnh tới DTS Ultra rồi đọc lại để xác nhận. Âm thanh hệ thống có thể thay đổi ngay lập tức.")
            .setPositiveButton("Gửi lệnh") { _, _ ->
                AudioStudio.setDts(a, enable) { ok, msg -> if (ok) Haptics.confirm(a.window.decorView); toast(if (ok) msg else "⚠ $msg") }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    // ------------------------------------------------------------------ 3. Equalizer

    private fun eqCard(): View {
        val s = st
        val c = card("Gaming Equalizer · 10 băng")
        val head = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(badge("PREVIEW ONLY", Ui.WARN))
            addView(Ui.tv(a, "  chưa áp dụng vào DTS", 12f, Ui.MUTED))
        }
        c.addView(head)
        c.addView(note(s.eqReason, Ui.DIM))
        c.addView(Ui.switchRow(a, "Bật EQ (xem trước)", "Không ảnh hưởng âm thanh hệ thống", AudioStudio.previewOn) {
            AudioStudio.setPreviewOn(a, !AudioStudio.previewOn)
        })
        val bands = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, 0) }
        for (i in 0 until Eq.BANDS) {
            val b = EqBandView(a, Eq.REF_LABELS[i], AudioStudio.previewOn,
                onChange = { g -> AudioStudio.setBand(a, i, g) }, onCommit = { AudioStudio.commitEq(a) })
            b.gain = AudioStudio.eqGains[i]
            bands.addView(b, LinearLayout.LayoutParams(0, WRAP, 1f))
        }
        c.addView(bands)
        c.addView(note("Nhãn tần số (Hz) là tham khảo — chưa xác minh với cấu hình thực tế của từng băng DTS. Gain −12…+12 dB theo giới hạn SDK.", Ui.DIM))
        c.addView(row(
            Ui.btn(a, "Reset", Ui.GRAY) { AudioStudio.resetEq(a); toast("Đã đưa EQ xem trước về 0 dB") },
            Ui.btn(a, "Lưu thành preset", Ui.GRAY) { promptSave() }
        ))
        return c
    }

    private fun promptSave() {
        val input = EditText(a).apply {
            hint = "Tên preset"; setSingleLine(); inputType = InputType.TYPE_CLASS_TEXT
            setTextColor(Ui.TEXT); setHintTextColor(Ui.DIM)
            setPadding(dp(20), dp(12), dp(20), dp(12))
        }
        AlertDialog.Builder(a, R.style.StretchX_Dialog)
            .setTitle("Lưu preset EQ")
            .setView(input)
            .setPositiveButton("Lưu") { _, _ ->
                val p = AudioStudio.saveUserPreset(a, input.text.toString())
                toast("Đã lưu preset “${p.name}” (chỉ lưu trong StretchX, chưa áp dụng vào DTS)")
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    // ------------------------------------------------------------------ 4. Preset

    private fun presetCard(): View {
        val c = card("Audio Presets")
        val all = Presets.all(a)
        val cur = Presets.matching(a, AudioStudio.eqGains)
        val tiles = all.map { p -> presetTile(p, cur?.id == p.id) }
        c.addView(grid(tiles))

        c.addView(Ui.tv(a, cur?.name ?: "Custom (đang chỉnh tay)", 15f, Ui.TEXT, true).apply { setPadding(0, dp(12), 0, 0) })
        c.addView(Ui.tv(a, cur?.desc ?: "Cấu hình EQ chưa trùng preset nào — bấm “Lưu thành preset” ở thẻ Equalizer để giữ lại.", 12f, Ui.MUTED))
        c.addView(EqCurveView(a, AudioStudio.eqGains.copyOf()), LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(6) })

        val badges = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(6), 0, 0) }
        badges.addView(badge("ĐANG XEM TRƯỚC", Ui.PINK))
        if (cur != null && !cur.builtin) badges.addView(badge("ĐÃ LƯU", Ui.OK), LinearLayout.LayoutParams(WRAP, WRAP).apply { leftMargin = dp(6) })
        c.addView(badges)
        c.addView(note("Chưa áp dụng vào DTS — cần backend Equalizer được xác minh (xem Chẩn đoán).", Ui.DIM))

        val actions = ArrayList<View>()
        actions.add(Ui.btn(a, "Reset", Ui.GRAY) { AudioStudio.resetEq(a) })
        if (cur != null && !cur.builtin) actions.add(Ui.btn(a, "Xóa preset", Ui.GRAY) { confirmDelete(cur) })
        c.addView(row(*actions.toTypedArray()))
        return c
    }

    private fun presetTile(p: AudioPreset, selected: Boolean): View {
        val r = dp(12).toFloat()
        val surf = SurfaceDrawable(Ui.SURFACE_HI, Ui.LINE, dp(1).toFloat(), r,
            glow = 0x66FF2E93, glowW = dp(3).toFloat(), selFill = Ui.PINK_DEEP)
        return LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = surf
            SelectionMotion.bind(this, surf, "audio_preset:${p.id}", selected)
            val icon = if (p.icon != 0) p.icon else R.drawable.ic_pr_custom
            addView(ImageView(a).apply { setImageResource(icon); setColorFilter(if (selected) Ui.PINK else Ui.MUTED) },
                LinearLayout.LayoutParams(dp(24), dp(24)))
            addView(Ui.tv(a, p.name, 13f, if (selected) Ui.TEXT else Ui.MUTED, true).apply { setPadding(0, dp(6), 0, 0); maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
            addView(Ui.tv(a, p.desc, 11f, Ui.DIM).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END })
            contentDescription = "Preset ${p.name}${if (selected) ", đang xem trước" else ""}"
            isClickable = true
            MotionPresets.attachPress(this)
            setOnClickListener { Haptics.tick(this); AudioStudio.loadPreset(a, p) }
        }
    }

    private fun confirmDelete(p: AudioPreset) {
        AlertDialog.Builder(a, R.style.StretchX_Dialog)
            .setTitle("Xóa preset “${p.name}”?")
            .setPositiveButton("Xóa") { _, _ -> AudioStudio.deleteUserPreset(a, p.id); toast("Đã xóa preset") }
            .setNegativeButton("Hủy", null)
            .show()
    }

    // ------------------------------------------------------------------ 5. Tương thích thiết bị / chẩn đoán

    private fun diagCard(): View {
        val s = st
        val c = card("Tương thích thiết bị")
        c.addView(row(Ui.actionBtn(a, "Chạy chẩn đoán", Ui.PINK, "audio_diag") { done -> AudioStudio.runDiagnostics(a) { ok -> done(ok) } }))

        if (s.diagRunning) {
            repeat(3) { c.addView(Ui.skeleton(a, 0, 40)) }
            c.addView(note("Đang kiểm tra ${s.diagStep}/${s.diagTotal}…", Ui.PINK))
        }
        if (s.reports.isEmpty() && !s.diagRunning) {
            c.addView(Ui.emptyIllustration(a, R.drawable.ill_empty_list, "Chưa có kết quả chẩn đoán",
                "Chạy để kiểm tra DTS, quyền, route âm thanh và khả năng điều khiển trên thiết bị này."))
            return c
        }
        if (s.reports.isNotEmpty()) {
            val counts = ApiStatus.values().map { st -> st to s.reports.count { it.status == st } }.filter { it.second > 0 }
            c.addView(note(counts.joinToString(" · ") { "${it.second} ${it.first.label.lowercase()}" }, Ui.MUTED))
            s.reports.forEach { c.addView(reportRow(it)) }
        }
        if (s.reportRaw.isNotBlank() && !s.diagRunning) {
            val raw = Ui.tv(a, s.reportRaw, 11f, Ui.MUTED).apply {
                typeface = android.graphics.Typeface.MONOSPACE; setTextIsSelectable(true); setPadding(0, dp(4), 0, dp(4))
            }
            c.addView(ExpandablePanel(a, "CHI TIẾT NÂNG CAO", "audio_diag_raw", raw))
            c.addView(row(Ui.btn(a, "Sao chép báo cáo", Ui.GRAY) {
                a.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("StretchX audio report", s.reportRaw))
                toast("Đã sao chép báo cáo (${s.reportRaw.length} ký tự)")
            }))
            c.addView(note("Báo cáo lúc ${at(s.reportAt)}", Ui.DIM))
        }
        return c
    }

    private fun reportRow(r: ApiReport): View {
        val (icon, color) = when (r.status) {
            ApiStatus.VERIFIED -> R.drawable.ic_toast_success to Ui.OK
            ApiStatus.PARTIAL -> R.drawable.ic_toast_warning to Ui.WARN
            ApiStatus.BLOCKED -> R.drawable.ic_toast_error to Ui.ERR
            ApiStatus.UNVERIFIED -> R.drawable.ic_toast_info to Ui.MUTED
            ApiStatus.UNSUPPORTED -> R.drawable.ic_toast_error to Ui.DIM
        }
        return LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, dp(2))
            addView(ImageView(a).apply { setImageResource(icon); setColorFilter(color) }, LinearLayout.LayoutParams(dp(18), dp(18)).apply { topMargin = dp(1) })
            addView(LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), 0, 0, 0)
                addView(LinearLayout(a).apply {
                    orientation = LinearLayout.HORIZONTAL
                    addView(Ui.tv(a, r.title, 13f, Ui.TEXT, true), LinearLayout.LayoutParams(0, WRAP, 1f))
                    addView(Ui.tv(a, r.status.label, 10f, color, true).apply { letterSpacing = 0.06f })
                })
                addView(Ui.tv(a, r.detail, 12f, Ui.MUTED).apply { maxLines = 3; ellipsize = TextUtils.TruncateAt.END })
            }, LinearLayout.LayoutParams(0, WRAP, 1f))
        }
    }
}
