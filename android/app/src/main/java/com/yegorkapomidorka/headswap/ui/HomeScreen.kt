package com.yegorkapomidorka.headswap.ui

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import com.yegorkapomidorka.headswap.AppTheme
import com.yegorkapomidorka.headswap.CarLifeState
import com.yegorkapomidorka.headswap.MainActivity
import com.yegorkapomidorka.headswap.R
import com.yegorkapomidorka.headswap.update.Updater

/** D-STREAM independent display dashboard. */
class HomeScreen(host: MainActivity) : Screen(host) {
    private val root = ctx.vbox()
    override val view: View get() = root

    private val updBox = ctx.vbox()
    private var updKey: String? = null
    private val heroBox = ctx.vbox(14)
    private val stagesBox = ctx.vbox()
    private val footer = ctx.vbox(8)
    private var lastDesk: DesktopHomeState? = null
    private var activation: PhoneActivationBlock? = null
    private val rings = ArrayList<ObjectAnimator>()

    init {
        val c = ctx
        // Wordmark remains LTR; the rest follows the user's layout direction.
        val header = c.hbox(12).apply {
            pad(c, 20, 12, 12, 12)
            minimumHeight = c.dp(72)
            val mark = FrameLayout(c).apply {
                background = c.glassSurface(12)
                addView(c.icon(R.drawable.ic_dstream_mark, 22, c.clr(R.color.on)),
                    FrameLayout.LayoutParams(c.dp(22), c.dp(22), Gravity.CENTER))
            }
            addView(mark, lp(c.dp(40), c.dp(40)))
            addView(c.vbox(3).apply {
                addView(c.text("D-STREAM", 23f, 700).apply {
                    layoutDirection = View.LAYOUT_DIRECTION_LTR
                    textDirection = View.TEXT_DIRECTION_LTR
                    textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                    letterSpacing = 0.035f
                })
                addView(c.text(c.getString(R.string.bm_own_launcher), 12f, 400, c.clr(R.color.on2)))
            }, lp(0, WRAP, 1f))
            addView(c.iconButton(R.drawable.ic_settings, c.clr(R.color.on), c.getString(R.string.home_settings)).apply {
                setOnClickListener { host.showSettings() }
            })
        }
        root.setBackgroundColor(c.clr(R.color.bg))
        root.addView(header, lp(MATCH, WRAP))
        root.addView(c.divider())
        val body = c.vbox(GlassDesign.PANEL_GAP).apply {
            pad(c, GlassDesign.PAGE_PADDING, GlassDesign.PAGE_PADDING,
                GlassDesign.PAGE_PADDING, GlassDesign.BOTTOM_PADDING)
        }
        body.addView(updBox, lp(MATCH, WRAP))
        body.addView(heroBox, lp(MATCH, WRAP))
        body.addView(footer, lp(MATCH, WRAP))
        body.addView(c.card(20).apply {
            pad(c, 4, 8, 4, 8)
            addView(stagesBox, lp(MATCH, WRAP))
        }, lp(MATCH, WRAP))
        root.addView(ScrollView(c).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(body, ViewGroup.LayoutParams(MATCH, WRAP))
        }, lp(MATCH, 0, 1f))
    }

    override fun onShow() {
        lastDesk = null
        updKey = null
        tick()
    }

    override fun onPermissionResult() {
        activation?.onPermissionResult()
    }

    override fun onHide() {
        rings.forEach { it.cancel() }
        rings.clear()
    }

    override fun tick() {
        refreshUpdate()
        tickDesktop()
    }

    /** Плашка «Доступна версия X»: не во время подключения к машине; крестик прячет её до следующей версии. */
    private fun refreshUpdate() {
        val c = ctx
        val rel = if (CarLifeState.running) null else Updater.banner(c)
        val key = if (rel == null) "" else "${rel.version}|${Updater.step}|${Updater.progress}"
        if (key == updKey) return
        updKey = key
        updBox.removeAllViews()
        if (rel == null) {
            updBox.visibility = View.GONE
            return
        }
        updBox.visibility = View.VISIBLE
        val sub = when (Updater.step) {
            Updater.Step.DOWNLOADING -> c.getString(R.string.upd_status_downloading, rel.version, Updater.progress)
            Updater.Step.INSTALLING -> c.getString(R.string.upd_status_installing)
            else -> c.getString(R.string.upd_banner_sub)
        }
        val row = c.hbox(14).apply {
            pad(c, 16, 10, 4, 10)
            background = c.rippleBg(c.glassSurface(16), 16)
            isClickable = true
            setOnClickListener { Updater.start(host) }
        }
        row.addView(c.icon(R.drawable.ic_download, 24, c.clr(R.color.acc)))
        row.addView(c.vbox(2).apply {
            addView(c.text(c.getString(R.string.upd_status_available, rel.version), 16f, 600))
            addView(c.text(sub, 14f, 400, c.clr(R.color.on2)))
        }, lp(0, WRAP, 1f))
        row.addView(c.iconButton(R.drawable.ic_close, c.clr(R.color.on2), c.getString(R.string.upd_later)).apply {
            setOnClickListener {
                Updater.dismiss(c, rel.version)
                refreshUpdate()
            }
        })
        updBox.addView(row, lp(MATCH, WRAP))
    }

    private fun tickDesktop() {
        val st = DesktopHomeStatus.current(ctx)
        if (st == lastDesk) return
        lastDesk = st
        renderDesktop(st)
    }

    /** Independent display status and available actions. */
    private fun renderDesktop(st: DesktopHomeState) {
        val c = ctx
        onHide()
        renderHero(st.tone, st.icon, st.title.get(c), st.sub.get(c), null)
        renderStages(st.stages)
        footer.removeAllViews()
        for (b in st.buttons) {
            footer.addView(
                when (b) {
                    DesktopButton.ACTIVATE -> c.primaryButton(c.getString(R.string.home_desk_btn_activate), R.drawable.ic_key).apply { setOnClickListener { activate() } }
                    DesktopButton.STOP -> c.outlineButton(c.getString(R.string.home_desk_btn_stop), R.drawable.ic_stop).apply { setOnClickListener { Actions.stopBridge(c) } }
                    DesktopButton.DIAG -> c.tonalButton(c.getString(R.string.diag_home_btn)).apply { setOnClickListener { host.showDiag() } }
                },
            )
        }
    }

    /** Тот же поток, что у шага ACTIVATE онбординга и блока в «Режиме»: PhoneActivationBlock без показа (embedded), кнопка здесь. */
    private fun activate() {
        val block = activation ?: PhoneActivationBlock(host, embedded = true).also { activation = it }
        block.activateNow()
    }

    /** Герой-карточка: тон, значок в кружке, заголовок в одну строку, подзаголовок и необязательная строка [note]. */
    private fun renderHero(tone: Tone, icon: HeroIcon, title: String, sub: String, note: String?) {
        val c = ctx
        val accent = c.clr(when (tone) {
            Tone.PRI -> R.color.acc
            Tone.OK -> R.color.ok
            Tone.WARN -> R.color.warn
            Tone.ERR -> R.color.err
        })
        heroBox.removeAllViews()
        heroBox.background = c.glassSurface(GlassDesign.HERO_RADIUS)
        heroBox.pad(c, 22, 22, 22, 22)
        val iconRes = when (icon) {
            HeroIcon.POWER -> R.drawable.ic_power
            HeroIcon.PLUG -> R.drawable.ic_plug
            HeroIcon.CAR -> R.drawable.ic_car
            HeroIcon.CAR_USB -> R.drawable.ic_car_usb
            HeroIcon.CAR_WIFI -> R.drawable.ic_car_wifi
            HeroIcon.REFRESH -> R.drawable.ic_refresh
            HeroIcon.ALERT -> R.drawable.ic_alert
            HeroIcon.KEY -> R.drawable.ic_key
        }
        heroBox.addView(c.hbox(12).apply {
            addView(View(c).apply {
                background = c.shape(accent, 2)
            }, lp(c.dp(4), c.dp(32)))
            addView(c.text(title, GlassDesign.STATUS_TEXT, 600).apply {
                letterSpacing = -0.025f
                // Do not truncate connection or error state, including translated text.
                setLineSpacing(c.dp(3).toFloat(), 1f)
            }, lp(0, WRAP, 1f))
            addView(FrameLayout(c).apply {
                background = c.shape(c.clr(R.color.surf2), 12)
                addView(c.icon(iconRes, 25, accent),
                    FrameLayout.LayoutParams(c.dp(25), c.dp(25), Gravity.CENTER))
            }, lp(c.dp(48), c.dp(48)))
        }, lp(MATCH, WRAP))
        heroBox.addView(c.vbox(6).apply {
            addView(c.text(sub, GlassDesign.BODY_TEXT, 400, c.clr(R.color.on2)).apply {
                setLineSpacing(c.dp(3).toFloat(), 1f)
            })
            note?.let { addView(c.text(it, 14f, 400, c.clr(R.color.on2))) }
        }, lp(MATCH, WRAP))
    }

    private fun renderStages(stages: List<Pair<UiText, Pair<StageState, UiText>>>) {
        val c = ctx
        stagesBox.removeAllViews()
        for ((index, item) in stages.withIndex()) {
            val (label, sm) = item
            if (index > 0) stagesBox.addView(c.divider(), lp(MATCH, c.dp(1)).margins(c, 16, 0, 16, 0))
            stagesBox.addView(stageRow(label.get(c), sm.first, sm.second.get(c)), lp(MATCH, WRAP))
        }
    }

    private fun stageRow(label: String, state: StageState, meta: String): View {
        val c = ctx
        val row = c.hbox(12).apply { minimumHeight = c.dp(56); pad(c, 14, 12, 14, 12) }
        row.addView(stageIcon(state), lp(c.dp(28), c.dp(28)))
        
        val metaColor = when (state) {
            StageState.ERR -> R.color.err
            StageState.PAUSE -> R.color.warn
            StageState.TODO, StageState.ACTIVE -> R.color.acc
            else -> R.color.on2
        }
        row.addView(c.vbox(4).apply {
            addView(c.text(label, 16f, 500, c.clr(R.color.on)))
            addView(c.text(meta, 13f, 400, c.clr(metaColor)))
        }, lp(0, WRAP, 1f))
        return row
    }

    private fun stageIcon(state: StageState): View {
        val c = ctx
        val box = FrameLayout(c)
        fun glyph(res: Int, tint: Int) = box.addView(c.icon(res, 16, tint), FrameLayout.LayoutParams(c.dp(16), c.dp(16), Gravity.CENTER))
        when (state) {
            StageState.DONE -> { box.background = c.oval(c.clr(R.color.ok)); glyph(R.drawable.ic_check, c.clr(R.color.onok)) }
            StageState.ACTIVE -> {
                val ring = ImageView(c).apply { setImageResource(AppTheme.res(R.drawable.ic_ring_active)) }
                box.addView(ring, FrameLayout.LayoutParams(c.dp(28), c.dp(28)))
                box.addView(View(c).apply { background = c.oval(c.clr(R.color.pri)) }, FrameLayout.LayoutParams(c.dp(8), c.dp(8), Gravity.CENTER))
                if (ValueAnimator.areAnimatorsEnabled()) {
                    rings.add(ObjectAnimator.ofFloat(ring, View.ROTATION, 0f, 360f).apply {
                        duration = GlassDesign.STATUS_ROTATION_MS
                        repeatCount = ObjectAnimator.INFINITE
                        interpolator = LinearInterpolator()
                        start()
                    })
                }
            }
            StageState.PAUSE -> { box.background = c.oval(c.clr(R.color.warnc)); glyph(R.drawable.ic_pause, c.clr(R.color.warn)) }
            StageState.ERR -> { box.background = c.oval(c.clr(R.color.err)); glyph(R.drawable.ic_close, c.clr(R.color.onerr)) }
            StageState.TODO -> {
                box.background = c.oval(c.clr(R.color.pri))
                box.addView(c.text("!", 16f, 700, c.clr(R.color.onpri)).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(MATCH, MATCH))
            }
            StageState.PEND -> box.background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(android.graphics.Color.TRANSPARENT)
                setStroke(c.dp(2), c.clr(R.color.line))
            }
        }
        return box
    }
}
