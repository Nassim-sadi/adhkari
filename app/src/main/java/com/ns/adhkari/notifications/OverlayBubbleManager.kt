package com.ns.adhkari.notifications

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.ns.adhkari.R
import com.ns.adhkari.model.ArabicFontChoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.math.abs

/**
 * Displays a Messenger-style floating Dhikr/Qur'an bubble over other apps when
 * SYSTEM_ALERT_WINDOW is granted. Tapping anywhere dismisses it; dragging repositions it.
 */
object OverlayBubbleManager {

    private const val TAG = "OverlayBubbleManager"
    private const val AUTO_DISMISS_MS = 25_000L
    private const val FULLSCREEN_PROBE_TIMEOUT_MS = 450L
    private val mainHandler = Handler(Looper.getMainLooper())
    private var currentView: View? = null
    private var autoDismissRunnable: Runnable? = null

    /**
     * Checks whether the foreground app appears to be in fullscreen/immersive mode
     * (status bar hidden) using a transient, zero-opacity, non-touchable overlay probe.
     * Requires zero extra permissions and fails open (returns false) on timeout or OEM error.
     */
    @SuppressLint("RtlHardcoded")
    suspend fun isFullscreenActiveAsync(context: Context): Boolean {
        val appContext = context.applicationContext
        if (!PermissionHealthHelper.canDrawOverlays(appContext)) return false
        return withTimeoutOrNull(FULLSCREEN_PROBE_TIMEOUT_MS) {
            withContext(Dispatchers.Main.immediate) {
                suspendCancellableCoroutine { cont ->
                    val finished = AtomicBoolean(false)
                    val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
                    if (wm == null) {
                        cont.resume(false)
                        return@suspendCancellableCoroutine
                    }

                    val probeView = View(appContext).apply {
                        alpha = 0f
                        isClickable = false
                        isFocusable = false
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    }

                    fun finish(isFullscreen: Boolean) {
                        if (finished.compareAndSet(false, true)) {
                            runCatching { wm.removeViewImmediate(probeView) }
                            if (cont.isActive) {
                                cont.resume(isFullscreen)
                            }
                        }
                    }

                    probeView.setOnApplyWindowInsetsListener { _, insets ->
                        val isFullscreen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            !insets.isVisible(WindowInsets.Type.statusBars())
                        } else {
                            @Suppress("DEPRECATION")
                            insets.systemWindowInsetTop == 0
                        }
                        finish(isFullscreen)
                        insets
                    }

                    val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    } else {
                        @Suppress("DEPRECATION")
                        WindowManager.LayoutParams.TYPE_PHONE
                    }

                    val probeParams = WindowManager.LayoutParams(
                        1,
                        WindowManager.LayoutParams.MATCH_PARENT,
                        windowType,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                        PixelFormat.TRANSLUCENT
                    ).apply {
                        gravity = Gravity.TOP or Gravity.LEFT
                        alpha = 0f
                    }

                    cont.invokeOnCancellation {
                        if (finished.compareAndSet(false, true)) {
                            mainHandler.post { runCatching { wm.removeViewImmediate(probeView) } }
                        }
                    }

                    runCatching {
                        wm.addView(probeView, probeParams)
                        probeView.requestApplyInsets()
                    }.onFailure { error ->
                        Log.w(TAG, "Fullscreen probe failed; allowing overlay", error)
                        finish(false)
                    }
                }
            }
        } ?: false
    }

    /**
     * Suspends until the overlay view has actually been added on the main thread, returning true
     * only when [WindowManager.addView] succeeds without throwing. Prefer this from background
     * BroadcastReceivers so the process is not frozen before the view is attached.
     */
    suspend fun showBubbleAsync(
        context: Context,
        text: String,
        fontChoice: ArabicFontChoice = ArabicFontChoice.AMIRI
    ): Boolean {
        val appContext = context.applicationContext
        if (!PermissionHealthHelper.canDrawOverlays(appContext)) return false
        val typeface = loadArabicTypeface(appContext, fontChoice)
        return withContext(Dispatchers.Main.immediate) {
            showBubbleOnMain(appContext, text, typeface)
        }
    }

    fun showBubble(
        context: Context,
        text: String,
        fontChoice: ArabicFontChoice = ArabicFontChoice.AMIRI
    ): Boolean {
        val appContext = context.applicationContext
        if (!PermissionHealthHelper.canDrawOverlays(appContext)) return false
        val typeface = loadArabicTypeface(appContext, fontChoice)
        return if (Looper.myLooper() == Looper.getMainLooper()) {
            showBubbleOnMain(appContext, text, typeface)
        } else {
            mainHandler.post { showBubbleOnMain(appContext, text, typeface) }
        }
    }

    @SuppressLint("RtlHardcoded")
    private fun showBubbleOnMain(
        appContext: Context,
        text: String,
        typeface: Typeface?
    ): Boolean {
        if (!PermissionHealthHelper.canDrawOverlays(appContext)) return false
        return runCatching {
            dismissImmediate(appContext)
            val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val density = appContext.resources.displayMetrics.density
            fun dp(value: Int): Int = (value * density).toInt()

            val isVerse = text.contains("﴿")
            val badgeText = if (isVerse) "آية وتدبّر" else "ذِكر عابر"

                val container = LinearLayout(appContext).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutDirection = View.LAYOUT_DIRECTION_RTL
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                }

                // Circular Messenger-style emerald/gold head badge
                val headBadge = TextView(appContext).apply {
                    this.text = if (isVerse) "آية" else "ذِكر"
                    setTextColor(Color.parseColor("#FFF8E7"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    typeface?.let { setTypeface(it, Typeface.BOLD) }
                    gravity = Gravity.CENTER
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(Color.parseColor("#0E4D45"))
                        setStroke(dp(2), Color.parseColor("#E09F3E"))
                    }
                }
                val headParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply {
                    marginEnd = dp(10)
                }
                container.addView(headBadge, headParams)

                // Crisp flat speech card next to the bubble head
                val cardLayout = LinearLayout(appContext).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), dp(10), dp(14), dp(10))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(18).toFloat()
                        setColor(Color.parseColor("#111B19"))
                        setStroke(dp(1), Color.parseColor("#2B4742"))
                    }
                }

                val headerRow = LinearLayout(appContext).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }

                val tagView = TextView(appContext).apply {
                    this.text = badgeText
                    setTextColor(Color.parseColor("#FBBF24"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    setTypeface(null, Typeface.BOLD)
                }
                val dismissHintView = TextView(appContext).apply {
                    this.text = "  •  اضغط للإخفاء ✕"
                    setTextColor(Color.parseColor("#9FB0AA"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                }
                headerRow.addView(tagView)
                headerRow.addView(dismissHintView)
                cardLayout.addView(headerRow)

                val bodyView = TextView(appContext).apply {
                    this.text = text
                    setTextColor(Color.parseColor("#F7F3EA"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                    typeface?.let { setTypeface(it) }
                    maxLines = 4
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(0, dp(4), 0, 0)
                }
                val maxTextWidth = (appContext.resources.displayMetrics.widthPixels * 0.66f).toInt()
                cardLayout.addView(
                    bodyView,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        // constrain width comfortably
                    }
                )
                bodyView.maxWidth = maxTextWidth

                container.addView(cardLayout)

                val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }

                val layoutParams = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    windowType,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.RIGHT
                    x = dp(12)
                    y = dp(96)
                }

                attachDragAndClickToDismiss(appContext, wm, container, layoutParams)
                container.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                    val metrics = appContext.resources.displayMetrics
                    val maxX = (metrics.widthPixels - v.width).coerceAtLeast(0)
                    val maxY = (metrics.heightPixels - v.height).coerceAtLeast(0)
                    val clampedX = layoutParams.x.coerceIn(0, maxX)
                    val clampedY = layoutParams.y.coerceIn(0, maxY)
                    if (clampedX != layoutParams.x || clampedY != layoutParams.y) {
                        layoutParams.x = clampedX
                        layoutParams.y = clampedY
                        runCatching { wm.updateViewLayout(v, layoutParams) }
                    }
                }
                wm.addView(container, layoutParams)
                currentView = container
            scheduleAutoDismiss(appContext)
            true
        }.getOrElse { error ->
            Log.w(TAG, "Failed to display overlay bubble", error)
            false
        }
    }

    fun dismiss(context: Context) {
        val appContext = context.applicationContext
        if (Looper.myLooper() == Looper.getMainLooper()) {
            dismissImmediate(appContext)
        } else {
            mainHandler.post { dismissImmediate(appContext) }
        }
    }

    private fun pauseAutoDismiss() {
        autoDismissRunnable?.let { mainHandler.removeCallbacks(it) }
        autoDismissRunnable = null
    }

    private fun scheduleAutoDismiss(context: Context) {
        pauseAutoDismiss()
        if (currentView == null) return
        val dismissTask = Runnable { dismissImmediate(context) }
        autoDismissRunnable = dismissTask
        mainHandler.postDelayed(dismissTask, AUTO_DISMISS_MS)
    }

    private fun dismissImmediate(context: Context) {
        pauseAutoDismiss()
        val view = currentView ?: return
        currentView = null
        runCatching {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            wm.removeViewImmediate(view)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragAndClickToDismiss(
        context: Context,
        wm: WindowManager,
        view: View,
        params: WindowManager.LayoutParams
    ) {
        var initialX = 0
        var initialY = 0
        var touchStartX = 0f
        var touchStartY = 0f
        var isDragging = false

        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    pauseAutoDismiss()
                    initialX = params.x
                    initialY = params.y
                    touchStartX = event.rawX
                    touchStartY = event.rawY
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (touchStartX - event.rawX).toInt()
                    val dy = (event.rawY - touchStartY).toInt()
                    if (abs(dx) > 14 || abs(dy) > 14) {
                        isDragging = true
                    }
                    if (isDragging) {
                        val metrics = context.resources.displayMetrics
                        val maxX = (metrics.widthPixels - view.width).coerceAtLeast(0)
                        val maxY = (metrics.heightPixels - view.height).coerceAtLeast(0)
                        params.x = (initialX + dx).coerceIn(0, maxX)
                        params.y = (initialY + dy).coerceIn(0, maxY)
                        runCatching { wm.updateViewLayout(view, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!isDragging) {
                        dismissImmediate(context)
                    } else {
                        scheduleAutoDismiss(context)
                    }
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    isDragging = false
                    scheduleAutoDismiss(context)
                    true
                }
                else -> false
            }
        }
    }

    private fun loadArabicTypeface(context: Context, choice: ArabicFontChoice): Typeface? {
        val resId = when (choice) {
            ArabicFontChoice.AMIRI -> R.font.amiri
            ArabicFontChoice.NOTO_NASKH -> R.font.noto_naskh_arabic
            ArabicFontChoice.SCHEHERAZADE -> R.font.scheherazade_new
        }
        return runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull()
    }
}
