package com.example.foldable

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.Point
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.doOnAttach
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.window.area.WindowAreaCapability
import androidx.window.area.WindowAreaController
import androidx.window.area.WindowAreaInfo
import androidx.window.area.WindowAreaPresentationSessionCallback
import androidx.window.area.WindowAreaSessionPresenter
import androidx.window.core.ExperimentalWindowApi
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import com.example.model.BookItem
import com.example.ui.theme.CoverGradientPalettes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class FoldablePosture {
    FLAT_OR_PHONE,
    BOOK_MODE,
    TABLETOP_MODE
}

enum class CoverScreenAvailability {
    UNSUPPORTED,
    AVAILABLE,
    ACTIVE
}

@Immutable
data class FoldableUiState(
    val posture: FoldablePosture = FoldablePosture.FLAT_OR_PHONE,
    val isSeparatingFold: Boolean = false,
    val hingeBoundsLeftPx: Int = 0,
    val hingeBoundsRightPx: Int = 0,
    val hingeBoundsWidthPx: Int = 0,
    val hingeBoundsTopPx: Int = 0,
    val hingeBoundsHeightPx: Int = 0,
    val coverScreenAvailability: CoverScreenAvailability = CoverScreenAvailability.UNSUPPORTED,
    val coverScreenStatusMessage: String = "Preview available"
)

/**
 * Root FrameLayout for the secondary cover display that guarantees full-screen measurement
 * even if an OEM `ExtensionWindowAreaPresentation` initially wraps its child with
 * `AT_MOST` or `UNSPECIFIED` measure specs instead of `EXACTLY`.
 */
internal class FullScreenCoverRootLayout(
    context: Context,
    private val displaySizeProvider: () -> Pair<Int, Int>
) : FrameLayout(context) {

    init {
        fitsSystemWindows = false
        setPadding(0, 0, 0, 0)
        clipToPadding = false
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val wMode = MeasureSpec.getMode(widthMeasureSpec)
        val hMode = MeasureSpec.getMode(heightMeasureSpec)
        val (fallbackW, fallbackH) = if (wMode != MeasureSpec.EXACTLY || hMode != MeasureSpec.EXACTLY) {
            displaySizeProvider()
        } else {
            0 to 0
        }
        super.onMeasure(
            resolveExactSpec(widthMeasureSpec, fallbackW),
            resolveExactSpec(heightMeasureSpec, fallbackH)
        )
    }

    private fun resolveExactSpec(spec: Int, fallbackPx: Int): Int {
        val mode = MeasureSpec.getMode(spec)
        val size = MeasureSpec.getSize(spec)
        return when {
            mode == MeasureSpec.EXACTLY -> spec
            mode == MeasureSpec.AT_MOST && size > 0 ->
                MeasureSpec.makeMeasureSpec(maxOf(size, fallbackPx), MeasureSpec.EXACTLY)
            fallbackPx > 0 -> MeasureSpec.makeMeasureSpec(fallbackPx, MeasureSpec.EXACTLY)
            else -> spec
        }
    }
}

/**
 * Configures a secondary cover-screen Presentation or cover preview Dialog window for
 * edge-to-edge full-screen display: full parent sizing, zero dialog margins/padding,
 * no dimming, cutout extension, and transient hidden system bars.
 */
internal fun configureFullScreenCoverWindow(window: Window) {
    try {
        window.setBackgroundDrawable(ColorDrawable(AndroidColor.BLACK))
    } catch (_: Throwable) {
    }
    try {
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.addFlags(
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS
        )
        window.setGravity(Gravity.FILL)
        window.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        window.attributes = window.attributes.apply {
            width = WindowManager.LayoutParams.MATCH_PARENT
            height = WindowManager.LayoutParams.MATCH_PARENT
            gravity = Gravity.FILL
            horizontalMargin = 0f
            verticalMargin = 0f
            x = 0
            y = 0
            windowAnimations = 0
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        window.decorView.setPadding(0, 0, 0, 0)
        window.decorView.fitsSystemWindows = false
    } catch (e: Throwable) {
        Log.w("FoldableController", "Could not apply full-screen window params: ${e.message}")
    }
    try {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    } catch (e: Throwable) {
        Log.w("FoldableController", "Could not hide cover system bars: ${e.message}")
    }
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
        try {
            @Suppress("DEPRECATION")
            window.statusBarColor = AndroidColor.TRANSPARENT
            @Suppress("DEPRECATION")
            window.navigationBarColor = AndroidColor.TRANSPARENT
        } catch (_: Throwable) {
        }
    }
}

internal class CoverViewHolder(
    val root: FrameLayout,
    val pageLabel: TextView,
    val percentLabel: TextView,
    val progressBar: ProgressBar,
    val structuralKey: String
) {
    fun updateProgress(book: BookItem) {
        val totalPages = book.totalPages.coerceAtLeast(1)
        val currentPageNum = (book.currentPage + 1).coerceIn(1, totalPages)
        val progressInt = book.progressPercent.toInt().coerceIn(0, 100)
        pageLabel.text = "${book.format.label}  ·  Page $currentPageNum of $totalPages"
        percentLabel.text = "$progressInt%"
        progressBar.progress = progressInt
    }
}

/**
 * Coordinates Jetpack WindowManager posture detection (for Galaxy Z Fold 8 and tablets)
 * and dual-screen cover display projection (`WindowAreaController.presentContentOnWindowArea`).
 *
 * Uses a lightweight native Android View (instead of ComposeView) on the secondary outer
 * display so presentation never crashes due to missing ViewTreeLifecycleOwner /
 * ViewTreeSavedStateRegistryOwner on the secondary Presentation context.
 */
@OptIn(ExperimentalWindowApi::class)
class FoldableController(
    private val activity: ComponentActivity
) : WindowAreaPresentationSessionCallback {

    private val mainExecutor = ContextCompat.getMainExecutor(activity)

    private val _state = MutableStateFlow(FoldableUiState())
    val state: StateFlow<FoldableUiState> = _state.asStateFlow()

    private var windowAreaController: WindowAreaController? = null
    private var dualScreenAreaInfo: WindowAreaInfo? = null
    private var activePresenter: WindowAreaSessionPresenter? = null
    private var activeBook: BookItem? = null
    private var activeViewHolder: CoverViewHolder? = null
    private var lastRenderedSignature: String? = null
    private var renderGeneration: Int = 0
    private var isStarted = false
    @Volatile
    private var coverBitmapCacheKey: String? = null
    @Volatile
    private var coverBitmapCache: Bitmap? = null

    private val presentationOperation = WindowAreaCapability.Operation.OPERATION_PRESENT_ON_AREA

    private val lifecycleObserver = LifecycleEventObserver { _, event ->
        when (event) {
            Lifecycle.Event.ON_STOP -> dismissCoverScreen()
            Lifecycle.Event.ON_DESTROY -> dispose()
            else -> Unit
        }
    }

    fun startObserving() {
        if (isStarted) return
        isStarted = true
        activity.lifecycle.addObserver(lifecycleObserver)
        observeWindowLayout()
        observeWindowAreas()
    }

    private fun observeWindowLayout() {
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                try {
                    WindowInfoTracker.getOrCreate(activity)
                        .windowLayoutInfo(activity)
                        .map { layoutInfo ->
                            val folding = layoutInfo.displayFeatures
                                .filterIsInstance<FoldingFeature>()
                                .firstOrNull()
                            val current = _state.value
                            if (folding == null) {
                                FoldableUiState(
                                    coverScreenAvailability = current.coverScreenAvailability,
                                    coverScreenStatusMessage = current.coverScreenStatusMessage
                                )
                            } else {
                                val posture = when {
                                    folding.state == FoldingFeature.State.HALF_OPENED &&
                                        folding.orientation == FoldingFeature.Orientation.VERTICAL ->
                                        FoldablePosture.BOOK_MODE
                                    folding.state == FoldingFeature.State.HALF_OPENED &&
                                        folding.orientation == FoldingFeature.Orientation.HORIZONTAL ->
                                        FoldablePosture.TABLETOP_MODE
                                    else -> FoldablePosture.FLAT_OR_PHONE
                                }
                                FoldableUiState(
                                    posture = posture,
                                    isSeparatingFold = folding.isSeparating,
                                    hingeBoundsLeftPx = folding.bounds.left,
                                    hingeBoundsRightPx = folding.bounds.right,
                                    hingeBoundsWidthPx = folding.bounds.width().coerceAtLeast(0),
                                    hingeBoundsTopPx = folding.bounds.top,
                                    hingeBoundsHeightPx = folding.bounds.height().coerceAtLeast(0),
                                    coverScreenAvailability = current.coverScreenAvailability,
                                    coverScreenStatusMessage = current.coverScreenStatusMessage
                                )
                            }
                        }
                        .distinctUntilChanged()
                        .collect { updated ->
                            _state.value = updated
                        }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    Log.w(TAG, "WindowInfoTracker unavailable: ${e.message}")
                }
            }
        }
    }

    private fun observeWindowAreas() {
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                try {
                    val controller = WindowAreaController.getOrCreate()
                    windowAreaController = controller
                    controller.windowAreaInfos.collect { infos ->
                        val target = infos.firstOrNull { info ->
                            info.type == WindowAreaInfo.Type.TYPE_REAR_FACING &&
                                info.getCapability(presentationOperation).status !=
                                WindowAreaCapability.Status.WINDOW_AREA_STATUS_UNSUPPORTED
                        } ?: infos.firstOrNull { info ->
                            info.getCapability(presentationOperation).status !=
                                WindowAreaCapability.Status.WINDOW_AREA_STATUS_UNSUPPORTED
                        }

                        dualScreenAreaInfo = target
                        val status = target?.getCapability(presentationOperation)?.status
                        val availability = when (status) {
                            WindowAreaCapability.Status.WINDOW_AREA_STATUS_ACTIVE ->
                                CoverScreenAvailability.ACTIVE
                            WindowAreaCapability.Status.WINDOW_AREA_STATUS_AVAILABLE ->
                                CoverScreenAvailability.AVAILABLE
                            else -> CoverScreenAvailability.UNSUPPORTED
                        }
                        val message = when (availability) {
                            CoverScreenAvailability.ACTIVE -> "Active"
                            CoverScreenAvailability.AVAILABLE -> "Ready"
                            CoverScreenAvailability.UNSUPPORTED -> "Unavailable on this device"
                        }
                        _state.value = _state.value.copy(
                            coverScreenAvailability = availability,
                            coverScreenStatusMessage = message
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    Log.w(TAG, "WindowAreaController unavailable on API ${Build.VERSION.SDK_INT}: ${e.message}")
                    _state.value = _state.value.copy(
                        coverScreenAvailability = CoverScreenAvailability.UNSUPPORTED,
                        coverScreenStatusMessage = "Unavailable on this device"
                    )
                }
            }
        }
    }

    fun showBookCoverOnOuterScreen(book: BookItem) {
        activeBook = book
        if (activity.isFinishing || activity.isDestroyed) return
        if (!activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return

        val presenter = activePresenter
        if (presenter != null) {
            renderStaticCover(presenter, book)
            return
        }
        val controller = windowAreaController ?: return
        val info = dualScreenAreaInfo ?: return
        val capability = try {
            info.getCapability(presentationOperation).status
        } catch (e: Throwable) {
            Log.w(TAG, "Could not query cover capability: ${e.message}")
            return
        }
        if (capability != WindowAreaCapability.Status.WINDOW_AREA_STATUS_AVAILABLE) return
        try {
            controller.presentContentOnWindowArea(
                token = info.token,
                activity = activity,
                executor = mainExecutor,
                windowAreaPresentationSessionCallback = this
            )
        } catch (e: Throwable) {
            Log.w(TAG, "Could not start dual-screen cover session: ${e.message}")
        }
    }

    fun toggleCoverScreen(book: BookItem): Boolean {
        if (activePresenter != null) {
            dismissCoverScreen()
            return false
        }
        if (_state.value.coverScreenAvailability == CoverScreenAvailability.AVAILABLE) {
            showBookCoverOnOuterScreen(book)
            return true
        }
        return false
    }

    fun dismissCoverScreen() {
        val presenter = activePresenter
        activePresenter = null
        activeViewHolder = null
        lastRenderedSignature = null
        renderGeneration++
        if (presenter != null) {
            try {
                presenter.close()
            } catch (e: Throwable) {
                Log.w(TAG, "Error closing cover presentation: ${e.message}")
            }
        }
    }

    override fun onSessionStarted(session: WindowAreaSessionPresenter) {
        activity.runOnUiThread {
            if (activity.isFinishing || activity.isDestroyed) {
                try {
                    session.close()
                } catch (_: Throwable) {}
                return@runOnUiThread
            }
            activePresenter = session
            activeViewHolder = null
            lastRenderedSignature = null
            renderGeneration++
            session.window?.let(::configureFullScreenCoverWindow)
            _state.value = _state.value.copy(
                coverScreenAvailability = CoverScreenAvailability.ACTIVE,
                coverScreenStatusMessage = "Active"
            )
            activeBook?.let { renderStaticCover(session, it) }
        }
    }

    private fun resolveFullDisplaySize(ctx: Context, window: Window?): Pair<Int, Int> {
        try {
            val wm = window?.windowManager
                ?: ctx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            if (wm != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val bounds = wm.maximumWindowMetrics.bounds
                    if (bounds.width() > 0 && bounds.height() > 0) {
                        return bounds.width() to bounds.height()
                    }
                } else {
                    val point = Point()
                    @Suppress("DEPRECATION")
                    wm.defaultDisplay?.getRealSize(point)
                    if (point.x > 0 && point.y > 0) {
                        return point.x to point.y
                    }
                }
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Could not query real outer display bounds: ${e.message}")
        }
        val metrics = ctx.resources.displayMetrics
        return metrics.widthPixels to metrics.heightPixels
    }

    private fun expandParentChainToFill(root: View) {
        var current: View? = root
        while (current != null) {
            try {
                current.fitsSystemWindows = false
                current.setPadding(0, 0, 0, 0)
                if (current is ViewGroup) {
                    current.clipChildren = false
                    current.clipToPadding = false
                }
                val lp = current.layoutParams
                if (lp != null) {
                    lp.width = ViewGroup.LayoutParams.MATCH_PARENT
                    lp.height = ViewGroup.LayoutParams.MATCH_PARENT
                    if (lp is ViewGroup.MarginLayoutParams) {
                        lp.setMargins(0, 0, 0, 0)
                    }
                    if (lp is FrameLayout.LayoutParams) {
                        lp.gravity = Gravity.FILL
                    }
                    current.layoutParams = lp
                }
            } catch (_: Throwable) {
            }
            val nextParent = current.parent
            current = if (nextParent is View) nextParent else null
        }
    }

    private fun renderStaticCover(session: WindowAreaSessionPresenter, book: BookItem) {
        val coverStamp = book.coverPath?.takeIf { it.isNotBlank() }?.let { path ->
            runCatching { File(path).lastModified() }.getOrDefault(0L)
        } ?: 0L
        val structuralKey = "${book.bookKey}|${book.coverPath}|$coverStamp|${book.title}|${book.author}"
        val signature = "$structuralKey|${book.currentPage}|${book.totalPages}|${book.progressPercent.toInt()}"
        if (signature == lastRenderedSignature) return

        // Fast path: update progress in place without tearing down the cover ImageView or window
        val existing = activeViewHolder
        if (existing != null && existing.structuralKey == structuralKey) {
            lastRenderedSignature = signature
            existing.updateProgress(book)
            session.window?.let(::configureFullScreenCoverWindow)
            return
        }

        lastRenderedSignature = signature
        val generation = ++renderGeneration
        val (fullW, fullH) = resolveFullDisplaySize(session.context, session.window)
        val targetW = fullW.coerceIn(720, 2400)
        val targetH = fullH.coerceIn(1080, 3200)

        activity.lifecycleScope.launch {
            val coverBmp = loadCoverBitmapSafely(book.coverPath, coverStamp, targetW, targetH)
            withContext(Dispatchers.Main) {
                if (
                    generation != renderGeneration ||
                    activePresenter !== session ||
                    activity.isFinishing ||
                    activity.isDestroyed
                ) {
                    return@withContext
                }
                try {
                    val window = session.window
                    if (window != null) {
                        configureFullScreenCoverWindow(window)
                    }
                    val holder = buildNativeCoverViewHolder(
                        ctx = session.context,
                        book = book,
                        coverBitmap = coverBmp,
                        structuralKey = structuralKey,
                        displaySizeProvider = { resolveFullDisplaySize(session.context, session.window) }
                    )
                    session.setContentView(holder.root)
                    activeViewHolder = holder

                    // Re-enforce full-screen sizing after setContentView, attach, and first layout pass
                    // because OEM Presentation implementations may overwrite window layout params.
                    enforceFullScreenCover(session, holder.root)
                    holder.root.doOnAttach { attached ->
                        if (activePresenter !== session || activeViewHolder !== holder) return@doOnAttach
                        enforceFullScreenCover(session, attached)
                    }
                    holder.root.post {
                        if (activePresenter !== session || activeViewHolder !== holder) return@post
                        enforceFullScreenCover(session, holder.root, requestLayout = true)
                    }
                } catch (e: Throwable) {
                    Log.w(TAG, "Failed to attach static outer cover view: ${e.message}")
                    lastRenderedSignature = null
                    activeViewHolder = null
                }
            }
        }
    }

    private fun enforceFullScreenCover(
        session: WindowAreaSessionPresenter,
        root: View,
        requestLayout: Boolean = false
    ) {
        session.window?.let(::configureFullScreenCoverWindow)
        expandParentChainToFill(root)
        if (requestLayout) root.requestLayout() else ViewCompat.requestApplyInsets(root)
    }

    private suspend fun loadCoverBitmapSafely(
        path: String?,
        lastModified: Long,
        targetMaxWidth: Int,
        targetMaxHeight: Int
    ): Bitmap? {
        if (path.isNullOrBlank()) return null
        val cacheKey = "$path|$lastModified|$targetMaxWidth|$targetMaxHeight"
        if (cacheKey == coverBitmapCacheKey && coverBitmapCache != null && coverBitmapCache?.isRecycled == false) {
            return coverBitmapCache
        }
        return withContext(Dispatchers.IO) {
            try {
                val file = File(path)
                if (!file.exists() || !file.canRead()) return@withContext null
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
                var sample = 1
                while (
                    (bounds.outWidth / (sample * 2)) >= targetMaxWidth &&
                    (bounds.outHeight / (sample * 2)) >= targetMaxHeight
                ) {
                    sample *= 2
                }
                val decoded = BitmapFactory.decodeFile(
                    file.absolutePath,
                    BitmapFactory.Options().apply {
                        inSampleSize = sample
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                        inScaled = false
                    }
                ) ?: return@withContext null
                coverBitmapCacheKey = cacheKey
                coverBitmapCache = decoded
                decoded
            } catch (e: Throwable) {
                Log.w(TAG, "Could not decode cover image for outer display: ${e.message}")
                null
            }
        }
    }

    /**
     * Pure native Android View tree for the outer cover OLED display:
     * zero Compose runtime dependency, zero lifecycle owner crashes, high-resolution
     * full-bleed book cover filling 100% of the outer screen with minimal bottom progress UI.
     */
    internal fun buildNativeCoverViewHolder(
        ctx: Context,
        book: BookItem,
        coverBitmap: Bitmap?,
        structuralKey: String = "",
        displaySizeProvider: () -> Pair<Int, Int> = {
            val dm = ctx.resources.displayMetrics
            dm.widthPixels to dm.heightPixels
        }
    ): CoverViewHolder {
        fun dp(value: Int): Int = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            ctx.resources.displayMetrics
        ).toInt()

        val baseColor = CoverGradientPalettes.baseColorForBook(book.coverDrawableKey, book.bookKey)
        val hasImageCover = coverBitmap != null && !coverBitmap.isRecycled

        val root = FullScreenCoverRootLayout(ctx, displaySizeProvider).apply {
            setBackgroundColor(if (hasImageCover) AndroidColor.BLACK else baseColor)
        }

        if (hasImageCover) {
            val imageView = ImageView(ctx).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    Gravity.FILL
                )
                adjustViewBounds = false
                cropToPadding = false
                setPadding(0, 0, 0, 0)
                scaleType = ImageView.ScaleType.CENTER_CROP
                setImageBitmap(coverBitmap)
            }
            root.addView(imageView)
        } else {
            // Minimal full-bleed editorial book-cloth fallback
            val frameBorder = View(ctx).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                ).apply {
                    setMargins(dp(24), dp(36), dp(24), dp(136))
                }
                background = GradientDrawable().apply {
                    setColor(AndroidColor.TRANSPARENT)
                    setStroke(dp(1), AndroidColor.parseColor("#33FFFFFF"))
                }
            }
            root.addView(frameBorder)

            val clothText = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(44), dp(48), dp(44), dp(148))
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }
            val bar = View(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(dp(40), dp(3)).apply {
                    bottomMargin = dp(20)
                }
                background = GradientDrawable().apply {
                    cornerRadius = dp(4).toFloat()
                    setColor(AndroidColor.parseColor("#E0FFFFFF"))
                }
            }
            val clothTitle = TextView(ctx).apply {
                text = book.title
                setTextColor(AndroidColor.parseColor("#F6F6F8"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 32f)
                typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
                maxLines = 5
                ellipsize = TextUtils.TruncateAt.END
            }
            val clothAuthor = TextView(ctx).apply {
                text = book.author.uppercase()
                setTextColor(AndroidColor.parseColor("#D4D4D8"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                letterSpacing = 0.14f
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, dp(12), 0, 0)
            }
            clothText.addView(bar)
            clothText.addView(clothTitle)
            clothText.addView(clothAuthor)
            root.addView(clothText)
        }

        // Minimal modern bottom progress dock over smooth dark vertical scrim
        val basePadH = dp(22)
        val basePadTop = dp(48)
        val basePadBottom = dp(26)

        val bottomDock = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(basePadH, basePadTop, basePadH, basePadBottom)
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    AndroidColor.TRANSPARENT,
                    AndroidColor.parseColor("#55000000"),
                    AndroidColor.parseColor("#C2000000"),
                    AndroidColor.parseColor("#E0000000")
                )
            )
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        }

        // Keep only the bottom progress UI clear of navigation bars / cutouts while the cover fills 100%
        ViewCompat.setOnApplyWindowInsetsListener(bottomDock) { view, windowInsets ->
            val safe = windowInsets.getInsets(
                WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.setPadding(
                basePadH + safe.left,
                basePadTop,
                basePadH + safe.right,
                basePadBottom + safe.bottom
            )
            windowInsets
        }

        val infoRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val leftStack = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(16)
            }
        }
        if (hasImageCover) {
            val titleCaption = TextView(ctx).apply {
                text = book.title
                setTextColor(AndroidColor.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            leftStack.addView(titleCaption)
        }
        val pageLabel = TextView(ctx).apply {
            setTextColor(AndroidColor.parseColor("#CCFFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, if (hasImageCover) dp(2) else 0, 0, 0)
        }
        leftStack.addView(pageLabel)

        val percentLabel = TextView(ctx).apply {
            setTextColor(AndroidColor.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            fontFeatureSettings = "tnum"
        }

        infoRow.addView(leftStack)
        infoRow.addView(percentLabel)
        bottomDock.addView(infoRow)

        val track = GradientDrawable().apply {
            cornerRadius = dp(4).toFloat()
            setColor(AndroidColor.parseColor("#42FFFFFF"))
        }
        val fill = ClipDrawable(
            GradientDrawable().apply {
                cornerRadius = dp(4).toFloat()
                setColor(AndroidColor.WHITE)
            },
            Gravity.START,
            ClipDrawable.HORIZONTAL
        )
        val progressBar = ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressDrawable = LayerDrawable(arrayOf(track, fill)).apply {
                setId(0, android.R.id.background)
                setId(1, android.R.id.progress)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(3)
            ).apply {
                topMargin = dp(12)
            }
        }
        bottomDock.addView(progressBar)

        root.addView(bottomDock)
        return CoverViewHolder(
            root = root,
            pageLabel = pageLabel,
            percentLabel = percentLabel,
            progressBar = progressBar,
            structuralKey = structuralKey
        ).also { it.updateProgress(book) }
    }

    override fun onSessionEnded(t: Throwable?) {
        activity.runOnUiThread {
            activePresenter = null
            activeViewHolder = null
            lastRenderedSignature = null
            renderGeneration++
            if (t != null) {
                Log.w(TAG, "Cover screen session ended with error: ${t.message}")
            }
            val available = try {
                dualScreenAreaInfo?.getCapability(presentationOperation)?.status ==
                    WindowAreaCapability.Status.WINDOW_AREA_STATUS_AVAILABLE
            } catch (_: Throwable) {
                false
            }
            _state.value = _state.value.copy(
                coverScreenAvailability = if (available) CoverScreenAvailability.AVAILABLE else CoverScreenAvailability.UNSUPPORTED,
                coverScreenStatusMessage = if (available) "Ready" else "Unavailable on this device"
            )
        }
    }

    override fun onContainerVisibilityChanged(isVisible: Boolean) {
        Log.d(TAG, "Outer cover screen visibility changed: $isVisible")
    }

    fun dispose() {
        activity.lifecycle.removeObserver(lifecycleObserver)
        dismissCoverScreen()
        coverBitmapCache = null
        coverBitmapCacheKey = null
    }

    private companion object {
        const val TAG = "FoldableController"
    }
}
