package com.bot.chessoverlay

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var status: TextView
    private lateinit var info: TextView
    private lateinit var trackingInfo: TextView
    private lateinit var diagInfo: TextView
    private lateinit var moveInput: EditText
    private lateinit var sideBtn: Button
    private lateinit var flipBtn: Button
    private lateinit var trackBtn: Button
    private lateinit var resetSyncBtn: Button
    private lateinit var captureBtn: Button

    private val captureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        val data = res.data
        if (res.resultCode == RESULT_OK && data != null) {
            val i = Intent(this, OverlayService::class.java)
            i.putExtra("code", res.resultCode)
            i.putExtra("data", data)
            ContextCompat.startForegroundService(this, i)
        } else {
            toast("Izin rekam layar ditolak")
        }
    }

    // Izin notifikasi (Android 13+) hanya memengaruhi tampilan notifikasi foreground
    // service, bukan syarat izin rekam layar. Apa pun hasilnya, alur capture dilanjutkan.
    private val notificationLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        launchScreenCapture()
    }

    private var notificationAsked = false
    private var awaitingOverlayPermission = false

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun makeButton(label: String, action: () -> Unit): Button {
        return Button(this).apply {
            text = label
            setOnClickListener { action() }
        }
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val pad = dp(16)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        status = TextView(this).apply {
            textSize = 20f
            setPadding(0, 0, 0, dp(6))
        }
        info = TextView(this).apply {
            textSize = 14f
            setPadding(0, 0, 0, dp(4))
        }
        trackingInfo = TextView(this).apply {
            textSize = 14f
            setPadding(0, 0, 0, pad)
        }

        diagInfo = TextView(this).apply {
            textSize = 13f
            setPadding(0, 0, 0, pad)
        }

        captureBtn = makeButton("") { toggleCapture() }
        sideBtn = makeButton("") { toggleSide() }
        flipBtn = makeButton("") { toggleFlip() }
        trackBtn = makeButton("") { toggleTracking() }
        resetSyncBtn = makeButton("Reset Sinkronisasi") {
            GameController.resetSync()
            toast("Sinkronisasi direset")
        }

        val resetBtn = makeButton("Partai baru (reset posisi awal)") {
            GameController.resetGame()
            toast("Posisi direset ke awal")
        }
        val undoBtn = makeButton("Batalkan langkah terakhir") {
            if (!GameController.undo()) toast("Tidak ada langkah untuk dibatalkan")
        }

        moveInput = EditText(this).apply {
            hint = "Manual (cadangan), contoh: e2e4 atau e7e8n"
            isSingleLine = true
        }
        val applyBtn = makeButton("Terapkan langkah manual") { applyTypedMove() }

        root.addView(status)
        root.addView(info)
        root.addView(trackingInfo)
        root.addView(diagInfo)
        root.addView(captureBtn)
        root.addView(sideBtn)
        root.addView(flipBtn)
        root.addView(trackBtn)
        root.addView(resetSyncBtn)
        root.addView(resetBtn)
        root.addView(undoBtn)
        root.addView(moveInput)
        root.addView(applyBtn)

        setContentView(ScrollView(this).apply { addView(root) })

        if (GameState.statusMsg.isEmpty()) GameController.recompute()
    }

    override fun onResume() {
        super.onResume()
        GameState.onChange = { refreshUi() }
        refreshUi()

        // Pengguna baru kembali dari layar izin overlay: lanjutkan otomatis.
        if (awaitingOverlayPermission) {
            awaitingOverlayPermission = false
            if (Settings.canDrawOverlays(this)) startCaptureFlow()
        }
    }

    override fun onPause() {
        super.onPause()
        GameState.onChange = null
    }

    private fun refreshUi() {
        status.text = GameState.statusMsg
        info.text = if (GameState.capturing) {
            if (GameState.boardVisible) "Rekam layar: aktif, papan game terdeteksi"
            else "Rekam layar: aktif, papan game belum terlihat (buka game-nya)"
        } else {
            "Rekam layar: mati"
        }

        val lastMoveText = if (GameState.lastDetectedMove.isNotEmpty()) GameState.lastDetectedMove else "-"
        val syncState = if (GameState.syncError) "TIDAK SINKRON" else "SINKRON"
        trackingInfo.text = if (GameState.trackingEnabled) {
            "Pelacakan: AKTIF ($syncState) | Langkah terakhir: $lastMoveText"
        } else {
            "Pelacakan: NONAKTIF (pastikan papan di posisi awal lalu tekan Mulai Pelacakan)"
        }

        diagInfo.text = diagnosisText()

        captureBtn.text = if (OverlayService.instance != null) "Hentikan Overlay & Rekam Layar"
        else "Aktifkan Overlay & Rekam Layar"

        sideBtn.text = if (GameState.myIsWhite) "Warna Bidak Saya: PUTIH"
        else "Warna Bidak Saya: HITAM"

        flipBtn.text = if (GameState.flipped) "Orientasi Papan: TERBALIK (Putih di Atas)"
        else "Orientasi Papan: NORMAL (Putih di Bawah)"

        trackBtn.text = if (GameState.trackingEnabled) "Hentikan Pelacakan Langkah"
        else "Mulai Pelacakan (Dari Posisi Awal)"

        resetSyncBtn.isEnabled = GameState.syncError || GameState.trackingEnabled
    }

    // Menjelaskan kenapa panah tampil atau tidak, supaya tidak perlu menebak.
    private fun diagnosisText(): String {
        val seen = if (GameState.lastHighlights.isEmpty()) "-"
        else GameState.lastHighlights.joinToString(", ")
        val turn = if (GameController.isMyTurn()) "giliran KAMU" else "giliran lawan"
        val mine = if (GameState.myIsWhite) "putih" else "hitam"
        val orient = if (GameState.flipped) "terbalik (putih di atas)" else "normal (putih di bawah)"

        val s = GameState.suggestion
        val reason = when {
            !GameState.capturing -> "overlay belum diaktifkan"
            !GameState.boardVisible -> "papan game tidak terbaca di layar"
            !GameState.trackingEnabled -> "pelacakan belum dimulai (tekan Mulai Pelacakan di posisi awal)"
            GameState.syncError -> "posisi tidak sinkron, tekan Reset Sinkronisasi"
            !GameController.isMyTurn() -> "sekarang giliran lawan, panah muncul saat giliranmu"
            s.length < 4 -> "langkah masih dihitung / belum ada saran"
            else -> "panah tampil: ${s.substring(0, 2)} -> ${s.substring(2, 4)}"
        }
        return "Diagnosis: highlight terbaca [$seen] | $turn | kamu $mine | orientasi $orient\n" +
            "Status panah: $reason"
    }

    private fun toggleCapture() {
        if (OverlayService.instance != null) {
            stopService(Intent(this, OverlayService::class.java))
            refreshUi()
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            awaitingOverlayPermission = true
            startActivity(intent)
            toast("Izinkan aplikasi tampil di atas aplikasi lain, lalu kembali")
            return
        }
        startCaptureFlow()
    }

    private fun startCaptureFlow() {
        if (Build.VERSION.SDK_INT >= 33 && !notificationAsked &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationAsked = true
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            launchScreenCapture()
        }
    }

    private fun launchScreenCapture() {
        val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        captureLauncher.launch(mpm.createScreenCaptureIntent())
    }

    private fun toggleSide() {
        GameState.myIsWhite = !GameState.myIsWhite
        GameController.recompute()
    }

    private fun toggleFlip() {
        GameState.flipped = !GameState.flipped
        GameController.notifyChange()
    }

    private fun toggleTracking() {
        if (GameState.trackingEnabled) {
            GameController.stopTracking()
            toast("Pelacakan dihentikan")
        } else {
            GameController.startTrackingFromInitialPosition()
            toast("Pelacakan dimulai dari posisi awal")
        }
    }

    private fun applyTypedMove() {
        val txt = moveInput.text.toString().trim().lowercase()
        if (txt.length < 4) {
            toast("Tulis langkah, contoh: e2e4")
            return
        }
        val newFen = ChessEngine.applyMove(GameState.fen, txt)
        if (newFen == null) {
            toast("Langkah tidak sah: $txt")
            return
        }
        GameState.lastDetectedMove = txt
        GameController.commit(newFen)
        moveInput.setText("")
    }
}
