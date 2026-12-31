package app.phonedive

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowInsetsController
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Nawaf AI (نواف إي آي) — Manasa Digital visual identity for Android.
 * Palette: mostly pure white (#FFFFFF), crisp ink black (#111111), muted gray (#6B7280),
 * soft pink surface (#FDECEC), and Manasa primary red (#E31E24) as a single strong accent per screen.
 * Typography: Cairo (700/800) for headings, buttons, numbers & Latin; Almarai (400/700) for body text.
 */
object DivePalette {
    // Typography & surfaces (Manasa Digital identity)
    const val INK = 0xFF111111.toInt()
    const val DETAIL = 0xFF6B7280.toInt()
    const val MUTED = 0xFF6B7280.toInt()
    const val HAIRLINE = 0x1A111111

    // Dominant white canvas + soft pink cards/alerts
    const val SKY_TOP = 0xFFFFFFFF.toInt()
    const val SKY_CALM_TOP = 0xFFFFFFFF.toInt()
    const val SKY_SHEET = 0xFFFDECEC.toInt()
    const val CARD_FILL = 0xFFFDECEC.toInt()
    const val FIELD_FILL = 0xFFFFFFFF.toInt()

    // Manasa brand accent (keep red as one focused touch per screen)
    const val MANASA_RED = 0xFFE31E24.toInt()
    const val MANASA_RED_DARK = 0xFFB9171C.toInt()
    const val SOFT_PINK = 0xFFFDECEC.toInt()

    // Backward-compatible semantic aliases used across existing views
    const val SKY_BLUE = MANASA_RED
    const val SKY_START = MANASA_RED
    const val SKY_DEEP = MANASA_RED_DARK
    const val SKY_CYAN = 0xFFFDECEC.toInt()
    const val SUN_GOLD = 0xFF111111.toInt()
    const val SUN_GLOW = 0xFFFDECEC.toInt()
    const val CORAL = MANASA_RED
    const val CORAL_DEEP = MANASA_RED_DARK
    const val SEA = 0xFF111111.toInt()
    const val SEA_LIGHT = 0xFF374151.toInt()

    enum class Hue(val start: Int, val end: Int) {
        SKY(0xFFFDECEC.toInt(), 0xFFFAD8D9.toInt()),
        SUN(0xFFFDECEC.toInt(), 0xFFFAD8D9.toInt()),
        CORAL(0xFFFDECEC.toInt(), 0xFFF8C6C8.toInt()),
        CLOUD(0xFFF5F5F5.toInt(), 0xFFE5E7EB.toInt()),
        TEAL(0xFFFDECEC.toInt(), 0xFFF5F5F5.toInt()),
    }
}

/**
 * Nawaf AI typography tokens matching the Manasa Digital identity:
 * - Cairo (700/800) for headings, buttons, numbers, and English text
 * - Almarai (400/700) for body copy and paragraphs
 * Falls back safely to system sans-serif if bundled .ttf fonts are not yet added to res/font/.
 */
object NawafType {
    const val TITLE_MIN_SP = 32f
    const val TITLE_MAX_SP = 40f
    const val SECTION_SP = 24f
    const val BODY_MIN_SP = 16f
    const val BODY_MAX_SP = 18f
    const val SMALL_MIN_SP = 13f
    const val SMALL_MAX_SP = 14f

    @Volatile private var cairoBold: android.graphics.Typeface? = null
    @Volatile private var cairoExtraBold: android.graphics.Typeface? = null
    @Volatile private var almaraiRegular: android.graphics.Typeface? = null
    @Volatile private var almaraiBold: android.graphics.Typeface? = null

    private fun loadFont(ctx: Context, name: String, style: Int): android.graphics.Typeface {
        val id = ctx.resources.getIdentifier(name, "font", ctx.packageName)
        if (id != 0) {
            try {
                val tf = androidx.core.content.res.ResourcesCompat.getFont(ctx, id)
                if (tf != null) return tf
            } catch (_: Throwable) {
            }
        }
        return android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, style)
    }

    fun heading(ctx: Context, extraBold: Boolean = true): android.graphics.Typeface {
        if (extraBold) {
            return cairoExtraBold ?: loadFont(ctx, "cairo_extrabold", android.graphics.Typeface.BOLD).also { cairoExtraBold = it }
        }
        return cairoBold ?: loadFont(ctx, "cairo_bold", android.graphics.Typeface.BOLD).also { cairoBold = it }
    }

    fun body(ctx: Context, bold: Boolean = false): android.graphics.Typeface {
        if (bold) {
            return almaraiBold ?: loadFont(ctx, "almarai_bold", android.graphics.Typeface.BOLD).also { almaraiBold = it }
        }
        return almaraiRegular ?: loadFont(ctx, "almarai_regular", android.graphics.Typeface.NORMAL).also { almaraiRegular = it }
    }
}

/** Configures transparent sunlit edge-to-edge bars with dark status/navigation glyphs. */
fun applyLightEdgeToEdge(activity: Activity) {
    val w = activity.window ?: return
    // Ensure PhoneWindow installs its DecorView before accessing insetsController (avoids NPE before setContentView).
    val decor = w.decorView
    @Suppress("DEPRECATION")
    w.statusBarColor = Color.TRANSPARENT
    @Suppress("DEPRECATION")
    w.navigationBarColor = Color.TRANSPARENT
    w.isNavigationBarContrastEnforced = false
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT < 35) w.setDecorFitsSystemWindows(false)
        decor.post {
            try {
                val flags = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                w.insetsController?.setSystemBarsAppearance(flags, flags)
            } catch (_: Throwable) {
            }
        }
    }
}

/** Applies airy blue-navy tinted shadow styling on API 28+ so frosted cards float cleanly on the sky. */
fun View.applySkyElevation(elevationDp: Float, spotTint: Int = 0x330C1E38) {
    val d = resources.displayMetrics.density
    elevation = elevationDp * d
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        outlineAmbientShadowColor = 0x160C1E38
        outlineSpotShadowColor = spotTint
    }
}

fun diveCardDrawable(d: Float, radiusDp: Float = 24f, strokeColor: Int = Color.WHITE, fillColor: Int = DivePalette.CARD_FILL): GradientDrawable =
    GradientDrawable().apply {
        setColor(fillColor)
        cornerRadius = radiusDp * d
        setStroke((1f * d).toInt().coerceAtLeast(1), strokeColor)
    }

fun diveFieldDrawable(d: Float, radiusDp: Float = 16f, strokeColor: Int = DivePalette.HAIRLINE): GradientDrawable =
    GradientDrawable().apply {
        setColor(DivePalette.FIELD_FILL)
        cornerRadius = radiusDp * d
        setStroke((1f * d).toInt().coerceAtLeast(1), strokeColor)
    }

fun diveGradientPill(d: Float, startColor: Int, endColor: Int, radiusDp: Float = 999f, strokeColor: Int = 0x45FFFFFF): GradientDrawable =
    GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(startColor, endColor)).apply {
        cornerRadius = radiusDp * d
        if (strokeColor != 0) setStroke((1f * d).toInt().coerceAtLeast(1), strokeColor)
    }

fun diveQuietPill(d: Float, radiusDp: Float = 999f): GradientDrawable =
    GradientDrawable().apply {
        setColor(DivePalette.FIELD_FILL)
        cornerRadius = radiusDp * d
        setStroke((1f * d).toInt().coerceAtLeast(1), 0x1D0C1E38)
    }

fun diveBadgeDrawable(d: Float, hue: DivePalette.Hue, radiusDp: Float = 11f): GradientDrawable =
    GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(hue.start, hue.end)).apply {
        cornerRadius = radiusDp * d
    }

/**
 * Full-bleed atmospheric sky canvas matching Mobile Dive's FlightSky architecture,
 * colored from PhoneDive's own App Icon (azure zenith, warm sunlight halo, lower cyan mist, whisper of coral).
 */
class DiveSkyDrawable(var calm: Boolean = false) : Drawable() {
    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bloomPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var lastW = 0
    private var lastH = 0
    private var lastCalm = calm

    private var baseShader: Shader? = null
    private var bloomAzure: Shader? = null
    private var bloomSun: Shader? = null
    private var bloomCyan: Shader? = null
    private var bloomCoral: Shader? = null

    private fun rebuild(bounds: Rect) {
        val w = bounds.width().toFloat().coerceAtLeast(1f)
        val h = bounds.height().toFloat().coerceAtLeast(1f)
        val r = min(w, h * 0.72f).coerceAtLeast(1f)
        // Clean dominant white canvas (Manasa rule: white dominates, soft pink whispers).
        baseShader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(Color.WHITE, Color.WHITE, if (calm) Color.WHITE else DivePalette.SOFT_PINK),
            floatArrayOf(0f, 0.78f, 1f),
            Shader.TileMode.CLAMP,
        )
        val mul = if (calm) 0.12f else 0.28f
        fun alphaColor(rgb: Int, a: Float): Int =
            ((a * mul * 255f).toInt().coerceIn(0, 255) shl 24) or (rgb and 0x00FFFFFF)

        bloomAzure = RadialGradient(
            w * 0.10f, h * 0.08f, r * 0.70f,
            intArrayOf(alphaColor(0xFDECEC, 0.65f), 0x00FDECEC),
            null, Shader.TileMode.CLAMP,
        )
        bloomSun = RadialGradient(
            w * 0.85f, h * 0.04f, r * 0.55f,
            intArrayOf(alphaColor(0xFDECEC, 0.35f), 0x00FDECEC),
            null, Shader.TileMode.CLAMP,
        )
        bloomCyan = RadialGradient(
            w * 0.08f, h * 0.55f, r * 0.50f,
            intArrayOf(alphaColor(0xFFFFFF, 0.0f), 0x00FFFFFF),
            null, Shader.TileMode.CLAMP,
        )
        bloomCoral = RadialGradient(
            w * 0.92f, h * 0.82f, r * 0.62f,
            intArrayOf(alphaColor(0xFDECEC, 0.45f), 0x00FDECEC),
            null, Shader.TileMode.CLAMP,
        )
        lastW = bounds.width()
        lastH = bounds.height()
        lastCalm = calm
    }

    fun setCalmMode(next: Boolean) {
        if (calm != next) {
            calm = next
            invalidateSelf()
        }
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return
        if (b.width() != lastW || b.height() != lastH || calm != lastCalm) rebuild(b)
        val bf = b.left.toFloat()
        val tf = b.top.toFloat()
        val rf = b.right.toFloat()
        val btm = b.bottom.toFloat()

        basePaint.shader = baseShader
        canvas.drawRect(bf, tf, rf, btm, basePaint)

        for (shader in arrayOf(bloomAzure, bloomSun, bloomCyan, bloomCoral)) {
            bloomPaint.shader = shader
            canvas.drawRect(bf, tf, rf, btm, bloomPaint)
        }
    }

    override fun setAlpha(alpha: Int) {
        basePaint.alpha = alpha
        bloomPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        basePaint.colorFilter = colorFilter
        bloomPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.OPAQUE
}

/** Shared Origami Paper Glider vector painter (directly matching PhoneDive's App Icon). */
internal object DiveGliderPainter {
    private val path = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }

    fun draw(canvas: Canvas, left: Float, top: Float, size: Float, outlined: Boolean = false) {
        fun x(f: Float) = left + size * f
        fun y(f: Float) = top + size * f

        // Soft drop shadow under the origami glider
        paint.shader = null
        paint.color = if (outlined) 0x1E0C1E38 else 0x360C1E38
        path.reset()
        path.moveTo(x(0.10f), y(0.47f))
        path.lineTo(x(0.92f), y(0.76f))
        path.lineTo(x(0.43f), y(0.88f))
        path.close()
        canvas.drawPath(path, paint)

        // A shader draws with the alpha of the paint color, so the wings need an opaque color again.
        paint.color = Color.WHITE
        // Vibrant warm amber-to-coral under-wing keel (prominently visible like AppIcon-1024.png)
        paint.shader = LinearGradient(
            x(0.26f), y(0.56f), x(0.90f), y(0.80f),
            0xFFFFAD33.toInt(), 0xFFF25A3B.toInt(), Shader.TileMode.CLAMP,
        )
        path.reset()
        path.moveTo(x(0.26f), y(0.54f))
        path.lineTo(x(0.90f), y(0.72f))
        path.lineTo(x(0.44f), y(0.84f))
        path.lineTo(x(0.31f), y(0.74f))
        path.close()
        canvas.drawPath(path, paint)

        // Upper folded bright origami wing
        paint.shader = LinearGradient(
            x(0.48f), y(0.14f), x(0.93f), y(0.71f),
            Color.WHITE, 0xFFECF6FF.toInt(), Shader.TileMode.CLAMP,
        )
        path.reset()
        path.moveTo(x(0.48f), y(0.14f))
        path.lineTo(x(0.93f), y(0.71f))
        path.lineTo(x(0.40f), y(0.46f))
        path.close()
        canvas.drawPath(path, paint)

        // Center origami fold shadow
        paint.shader = LinearGradient(
            x(0.40f), y(0.46f), x(0.93f), y(0.71f),
            0xFFB6D9F8.toInt(), 0xFF8CBCEB.toInt(), Shader.TileMode.CLAMP,
        )
        path.reset()
        path.moveTo(x(0.40f), y(0.46f))
        path.lineTo(x(0.93f), y(0.71f))
        path.lineTo(x(0.30f), y(0.59f))
        path.close()
        canvas.drawPath(path, paint)

        // Front pure crisp white folded wing
        paint.shader = LinearGradient(
            x(0.07f), y(0.41f), x(0.93f), y(0.71f),
            Color.WHITE, 0xFFF3F9FF.toInt(), Shader.TileMode.CLAMP,
        )
        path.reset()
        path.moveTo(x(0.07f), y(0.41f))
        path.lineTo(x(0.36f), y(0.36f))
        path.lineTo(x(0.93f), y(0.71f))
        path.lineTo(x(0.22f), y(0.55f))
        path.close()
        canvas.drawPath(path, paint)
        paint.shader = null

        if (outlined) {
            edgePaint.color = 0x520C1E38
            edgePaint.strokeWidth = (size * 0.036f).coerceAtLeast(1.3f)
            path.reset()
            path.moveTo(x(0.07f), y(0.41f))
            path.lineTo(x(0.36f), y(0.36f))
            path.lineTo(x(0.48f), y(0.14f))
            path.lineTo(x(0.93f), y(0.71f))
            path.lineTo(x(0.44f), y(0.84f))
            path.lineTo(x(0.31f), y(0.74f))
            path.lineTo(x(0.28f), y(0.57f))
            path.lineTo(x(0.22f), y(0.55f))
            path.close()
            canvas.drawPath(path, edgePaint)
        }
    }
}

/** Crisp vector header wordmark emblem showing PhoneDive's Origami Glider. */
class DiveGliderView(context: Context) : View(context) {
    override fun onDraw(canvas: Canvas) {
        val side = min(width, height).toFloat()
        if (side <= 0f) return
        DiveGliderPainter.draw(canvas, (width - side) / 2f, (height - side) / 2f, side, outlined = true)
    }
}

/**
 * Floating 6-lobe scalloped glass cloud emblem inspired by Mobile Dive's FlightCloud,
 * rendered in PhoneDive's AppIcon sky-blue, sunlit gold, and coral-amber palette with
 * the Origami Paper Glider floating inside. Gently hovers at rest and spins on tap.
 */
class DiveCloudView(context: Context) : View(context) {
    var live: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }
    var alert: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private var phase = 0f
    private var spinTurns = 0f
    private var animator: ValueAnimator? = null

    private val cloudPath = Path()
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val symbolPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
        strokeCap = Paint.Cap.ROUND
    }

    init {
        isClickable = true
        setOnClickListener {
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            spin()
        }
    }

    fun spin() {
        if (!animatorsEnabled()) return
        spinTurns += 360f
        animate()
            .rotation(spinTurns)
            .setDuration(680L)
            .setInterpolator(OvershootInterpolator(1.25f))
            .start()
    }

    private fun animatorsEnabled(): Boolean = runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }.getOrDefault(true)

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startMotionIfVisible()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) startMotionIfVisible() else stopMotion()
    }

    private fun startMotionIfVisible() {
        if (!animatorsEnabled() || visibility != VISIBLE || animator != null) return
        animator = ValueAnimator.ofFloat(0f, (Math.PI * 2.0).toFloat()).apply {
            duration = 3800L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                phase = it.animatedValue as Float
                postInvalidateOnAnimation()
            }
            start()
        }
    }

    private fun stopMotion() {
        animator?.cancel()
        animator = null
    }

    override fun onDetachedFromWindow() {
        stopMotion()
        super.onDetachedFromWindow()
    }

    private fun buildCloudPath(cx: Float, cy: Float, side: Float) {
        cloudPath.reset()
        val turn = (Math.PI / 3.0)
        fun px(angle: Double, r: Double) = (cx + side * r * cos(angle)).toFloat()
        fun py(angle: Double, r: Double) = (cy + side * r * sin(angle)).toFloat()
        for (n in 0 until 6) {
            val a = n * turn + 0.14
            val sx = px(a - turn * 0.45, 0.457)
            val sy = py(a - turn * 0.45, 0.457)
            if (n == 0) cloudPath.moveTo(sx, sy)
            cloudPath.cubicTo(
                px(a - 0.247, 0.555), py(a - 0.247, 0.555),
                px(a + 0.247, 0.555), py(a + 0.247, 0.555),
                px(a + turn * 0.45, 0.457), py(a + turn * 0.45, 0.457),
            )
            cloudPath.quadTo(
                px(a + turn * 0.50, 0.444), py(a + turn * 0.50, 0.444),
                px(a + turn * 0.55, 0.457), py(a + turn * 0.55, 0.457),
            )
        }
        cloudPath.close()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val side = min(w, h) * 0.78f
        val cx = w / 2f
        val cy = h / 2f
        val wave = sin(phase.toDouble()).toFloat()
        val d = resources.displayMetrics.density
        val bobY = wave * 2.8f * d
        val breathScale = if (live) 1.0f + 0.032f * wave else 1.0f + 0.012f * wave

        val rootSave = canvas.save()
        canvas.translate(0f, bobY)
        canvas.scale(breathScale, breathScale, cx, cy)
        val left = cx - side / 2f
        val top = cy - side / 2f

        // Soft colored ambient halo beneath the cloud
        val haloColor = when {
            alert -> 0x48D93F41
            live -> 0x480D9488
            else -> 0x45218DFA
        }
        glowPaint.shader = RadialGradient(
            cx, cy + side * 0.08f, side * 0.62f,
            intArrayOf(haloColor, 0x00218DFA), null, Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy + side * 0.08f, side * 0.62f, glowPaint)

        buildCloudPath(cx, cy, side)

        // Clipped multi-layer iridescent glass cloud fill
        val save = canvas.save()
        canvas.clipPath(cloudPath)

        val baseColors = when {
            alert -> intArrayOf(DivePalette.SUN_GOLD, DivePalette.CORAL, DivePalette.CORAL_DEEP)
            live -> intArrayOf(0xFF4CEBD6.toInt(), DivePalette.SEA_LIGHT, DivePalette.SKY_BLUE, DivePalette.SUN_GOLD)
            else -> intArrayOf(0xFF62D8FF.toInt(), DivePalette.SKY_BLUE, DivePalette.SKY_DEEP, 0xFFFCAB70.toInt())
        }
        fillPaint.shader = LinearGradient(left, top, left + side, top + side, baseColors, null, Shader.TileMode.CLAMP)
        canvas.drawRect(left, top, left + side, top + side, fillPaint)

        // Top warm sunlit golden halo (honoring AppIcon zenith)
        fillPaint.shader = RadialGradient(
            left + side * (0.50f + wave * 0.05f), top + side * 0.10f, side * 0.46f,
            intArrayOf(0xB8FFE4AD.toInt(), 0x00FFE4AD), null, Shader.TileMode.CLAMP,
        )
        canvas.drawRect(left, top, left + side, top + side, fillPaint)

        // Moving bright sky-cyan internal bloom
        fillPaint.shader = RadialGradient(
            left + side * (0.28f + wave * 0.10f), top + side * 0.42f, side * 0.50f,
            intArrayOf(if (alert) 0x44FFF2CC else 0xD46BE8FF.toInt(), 0x006BE8FF), null, Shader.TileMode.CLAMP,
        )
        canvas.drawRect(left, top, left + side, top + side, fillPaint)

        // Warm coral-amber sunset shimmer on lower right
        fillPaint.shader = RadialGradient(
            left + side * 0.78f, top + side * 0.86f, side * 0.42f,
            intArrayOf(if (alert) 0xD8F0654A.toInt() else 0x9EF0654A.toInt(), 0x00F0654A), null, Shader.TileMode.CLAMP,
        )
        canvas.drawRect(left, top, left + side, top + side, fillPaint)

        // Glossy top-left white specular highlight
        fillPaint.shader = RadialGradient(
            left + side * (0.31f + wave * 0.03f), top + side * 0.16f, side * 0.21f,
            intArrayOf(0xD8FFFFFF.toInt(), 0x44FFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP,
        )
        canvas.drawRect(left, top, left + side, top + side, fillPaint)

        // Subtle lower-right glass caustic
        fillPaint.shader = RadialGradient(
            left + side * 0.79f, top + side * 0.75f, side * 0.13f,
            intArrayOf(0x8EFFFFFF.toInt(), 0x00FFFFFF), null, Shader.TileMode.CLAMP,
        )
        canvas.drawRect(left, top, left + side, top + side, fillPaint)

        // Soft blown-glass frosted inner rim (flush with edge, zero detached ring)
        strokePaint.shader = null
        strokePaint.color = 0x80FFFFFF.toInt()
        strokePaint.strokeWidth = side * 0.085f
        canvas.drawPath(cloudPath, strokePaint)

        strokePaint.color = 0xE6FFFFFF.toInt()
        strokePaint.strokeWidth = side * 0.026f
        canvas.drawPath(cloudPath, strokePaint)

        canvas.restoreToCount(save)

        // Delicate specular sky-glass edge flush on the cloud silhouette
        strokePaint.color = if (alert) 0x3AD93F41 else 0x38218DFA
        strokePaint.strokeWidth = (side * 0.006f).coerceAtLeast(1.2f)
        canvas.drawPath(cloudPath, strokePaint)

        // Foreground icon inside the cloud
        if (alert) {
            symbolPaint.strokeWidth = side * 0.075f
            symbolPaint.style = Paint.Style.STROKE
            canvas.drawLine(cx, cy - side * 0.17f, cx, cy + side * 0.05f, symbolPaint)
            symbolPaint.style = Paint.Style.FILL
            canvas.drawCircle(cx, cy + side * 0.165f, side * 0.044f, symbolPaint)
        } else if (live) {
            // Crisp 3-bar live voice waveform
            symbolPaint.style = Paint.Style.STROKE
            symbolPaint.strokeWidth = side * 0.068f
            val h1 = side * (0.11f + 0.04f * sin((phase * 2f).toDouble()).toFloat())
            val h2 = side * (0.20f + 0.05f * cos((phase * 2.4f).toDouble()).toFloat())
            val h3 = side * (0.12f - 0.04f * sin((phase * 1.8f).toDouble()).toFloat())
            val dx = side * 0.13f
            canvas.drawLine(cx - dx, cy - h1, cx - dx, cy + h1, symbolPaint)
            canvas.drawLine(cx, cy - h2, cx, cy + h2, symbolPaint)
            canvas.drawLine(cx + dx, cy - h3, cx + dx, cy + h3, symbolPaint)
        } else {
            val gliderSize = side * 0.60f
            DiveGliderPainter.draw(canvas, cx - gliderSize / 2f - side * 0.01f, cy - gliderSize / 2f + side * 0.01f, gliderSize, outlined = false)
        }
        canvas.restoreToCount(rootSave)
    }
}
