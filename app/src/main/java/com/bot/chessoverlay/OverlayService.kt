package com.bot.chessoverlay

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import androidx.core.app.NotificationCompat

class OverlayService : Service() {

    companion object {
        private const val TAG = "ChessOverlay"
        private const val CAPTURE_INTERVAL_MS = 200L
        private const val WAITING_MSG = "Menunggu langkah..."

        @Volatile
        var instance: OverlayService? = null
    }

    // Diset true di awal onDestroy agar loop capture tidak menjadwalkan ulang
    // dan hasil capture yang masih berjalan tidak dikirim ke main thread.
    @Volatile
    private var stopping = false

    private lateinit var windowManager: WindowManager
    private var arrow: ArrowView? = null

    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null
    private var display: VirtualDisplay? = null
    private var thread: HandlerThread? = null
    private var bg: Handler? = null
    private val main = Handler(Looper.getMainLooper())

    private var started = false
    private val moveSynchronizer = MoveSynchronizer()

    override fun onBind(intent: Intent?): IBinder? = null

    @Suppress("DEPRECATION")
    override fun onCreate() {
        super.onCreate()
        stopping = false
        instance = this
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val dm = DisplayMetrics()
        windowManager.defaultDisplay.getRealMetrics(dm)

        val view = ArrowView(this)
        arrow = view

        // TYPE_APPLICATION_OVERLAY baru ada di API 26; minSdk 24 butuh TYPE_PHONE.
        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            dm.widthPixels,
            dm.heightPixels,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
            // Android 12+ memblokir sentuhan yang menembus overlay tidak tepercaya
            // dengan opacity > 0,8. Di Android 10/11 alpha penuh tetap dipakai.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alpha = 0.79f
            }
        }
        try {
            windowManager.addView(view, params)
        } catch (e: Exception) {
            Log.e(TAG, "Gagal memasang overlay", e)
        }
        sync()
    }

    @Suppress("DEPRECATION")
    private fun readData(intent: Intent?): Intent? {
        if (intent == null) return null
        return if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra("data", Intent::class.java)
        } else {
            intent.getParcelableExtra<Intent>("data")
        }
    }

    private fun startAsForeground() {
        val chId = "chess_overlay"
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(chId, "Catur Overlay", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val n = NotificationCompat.Builder(this, chId)
            .setContentTitle("Catur Overlay aktif")
            .setContentText("Membaca papan game dari layar")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(1, n)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (started) return START_NOT_STICKY
        started = true

        val code = intent?.getIntExtra("code", 0) ?: 0
        val data = readData(intent)
        if (data == null || code == 0) {
            stopSelf()
            return START_NOT_STICKY
        }

        try {
            startAsForeground()
            val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val proj = mpm.getMediaProjection(code, data)
            projection = proj
            setupCapture(proj)
        } catch (e: Exception) {
            Log.e(TAG, "Gagal memulai capture", e)
            stopSelf()
            return START_NOT_STICKY
        }

        GameState.capturing = true
        if (GameState.trackingEnabled) {
            GameController.recompute()
        } else {
            GameState.statusMsg = "Overlay aktif. Tekan 'Mulai Pelacakan' di posisi awal."
            GameController.notifyChange()
        }
        return START_NOT_STICKY
    }

    @Suppress("DEPRECATION")
    private fun setupCapture(proj: MediaProjection) {
        val dm = DisplayMetrics()
        windowManager.defaultDisplay.getRealMetrics(dm)
        val cw = dm.widthPixels / 2
        val ch = dm.heightPixels / 2

        val t = HandlerThread("capture")
        t.start()
        thread = t
        val handler = Handler(t.looper)
        bg = handler

        proj.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                main.post { stopSelf() }
            }
        }, handler)

        val rd = ImageReader.newInstance(cw, ch, PixelFormat.RGBA_8888, 2)
        reader = rd
        display = proj.createVirtualDisplay(
            "chess-capture",
            cw, ch, dm.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            rd.surface, null, handler
        )
        handler.post(loop)
    }

    private val loop = object : Runnable {
        override fun run() {
            if (stopping) return
            try {
                grab()
            } catch (e: Exception) {
                if (!stopping) Log.e(TAG, "Capture loop error", e)
            }
            if (!stopping) {
                bg?.postDelayed(this, CAPTURE_INTERVAL_MS)
            }
        }
    }

    private fun grab() {
        if (stopping) return
        val rd = reader ?: return
        val img = rd.acquireLatestImage() ?: return
        try {
            val plane = img.planes[0]
            val buf = plane.buffer
            val rowStride = plane.rowStride
            val pixStride = plane.pixelStride
            val w = img.width
            val h = img.height

            // Geometri papan dikalibrasi untuk portrait. Ukuran capture ditetapkan saat
            // service dibuat, jadi setelah rotasi layar tidak ada papan yang valid:
            // laporkan "papan tidak terlihat" daripada membaca piksel yang salah.
            val res = if (w > h) {
                BoardReader.Result(false, emptyList())
            } else {
                BoardReader.analyze(w, h, GameState.flipped) { x, y ->
                    val o = y * rowStride + x * pixStride
                    val r = buf.get(o).toInt() and 0xFF
                    val g = buf.get(o + 1).toInt() and 0xFF
                    val b = buf.get(o + 2).toInt() and 0xFF
                    (r shl 16) or (g shl 8) or b
                }
            }
            if (!stopping) {
                main.post {
                    if (!stopping) onObservation(res.present, res.highlights)
                }
            }
        } finally {
            img.close()
        }
    }

    // Berjalan di thread utama.
    private fun onObservation(present: Boolean, hl: List<String>) {
        val sortedHl = hl.sorted()
        if (present != GameState.boardVisible || sortedHl != GameState.lastHighlights) {
            GameState.boardVisible = present
            GameState.lastHighlights = sortedHl
            GameController.notifyChange()
        }

        if (!present || !GameState.trackingEnabled) {
            moveSynchronizer.resetPending()
            return
        }

        if (hl.isEmpty()) {
            moveSynchronizer.observe(GameState.fen, hl)
            // Setelah 8 sampel kosong kondisi ini terus benar; update UI sekali saja.
            if (moveSynchronizer.isBoardResetDetected() &&
                GameState.fen != GameState.START_FEN &&
                GameState.statusMsg != WAITING_MSG
            ) {
                GameState.statusMsg = WAITING_MSG
                GameController.notifyChange()
            }
            return
        }

        if (GameState.syncError) {
            return
        }

        val syncResult = moveSynchronizer.observe(
            fen = GameState.fen,
            highlights = hl,
            allowMirror = GameState.history.isEmpty() && GameState.fen == GameState.START_FEN
        )

        if (syncResult != null) {
            if (syncResult.mirrored) {
                // Papan game diputar (pemain di bawah = hitam): ikuti orientasinya dan
                // anggap bidak "saya" adalah sisi yang ada di bawah layar.
                GameState.flipped = !GameState.flipped
                GameState.myIsWhite = !GameState.flipped
                sync()
            }
            GameState.lastDetectedMove = syncResult.detectedMove
            if (syncResult.outOfSync) {
                GameController.markOutOfSync(syncResult.detectedMove)
            } else {
                GameController.commit(syncResult.fen)
                if (syncResult.assumedQueenPromotion) {
                    GameState.statusMsg = "Promosi dianggap Ratu, cek manual kalo lu promosi jadi lain"
                    GameController.notifyChange()
                }
            }
            return
        }
    }

    fun resetSynchronizerOnly() {
        moveSynchronizer.reset()
    }

    fun resetTracking() {
        moveSynchronizer.reset()
        sync()
    }

    // Menggambar ulang panah dan lingkaran hijau hanya jika posisi terverifikasi & sinkron.
    fun sync() {
        val v = arrow ?: return
        v.flipped = GameState.flipped
        v.show = GameState.boardVisible &&
                 GameState.trackingEnabled &&
                 !GameState.syncError
        val s = GameState.suggestion
        if (!GameState.syncError && s.length >= 4) {
            v.fromSq = (s[1] - '1') * 8 + (s[0] - 'a')
            v.toSq = (s[3] - '1') * 8 + (s[2] - 'a')
        } else {
            v.fromSq = -1
            v.toSq = -1
        }
        v.invalidate()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopping = true
        bg?.removeCallbacksAndMessages(null)
        main.removeCallbacksAndMessages(null)
        instance = null
        GameState.capturing = false
        GameState.boardVisible = false
        moveSynchronizer.reset()
        try {
            display?.release()
        } catch (e: Exception) {
            Log.w(TAG, "release VirtualDisplay", e)
        }
        try {
            reader?.close()
        } catch (e: Exception) {
            Log.w(TAG, "close ImageReader", e)
        }
        try {
            projection?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "stop MediaProjection", e)
        }
        thread?.quitSafely()
        val v = arrow
        if (v != null) {
            try {
                windowManager.removeView(v)
            } catch (e: Exception) {
                Log.w(TAG, "remove overlay view", e)
            }
        }
        arrow = null
        GameState.onChange?.invoke()
    }
}
