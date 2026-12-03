package app.toque.ui.screens

import android.graphics.Color
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import app.toque.Prefs
import app.toque.core.i18n.tr
import app.toque.core.machine.Snapshot
import app.toque.core.protocol.Mcc
import app.toque.core.ring.Rgb
import app.toque.ui.Icon
import app.toque.ui.KnobLight
import app.toque.ui.MainActivity
import app.toque.ui.Screen
import app.toque.ui.Ui
import app.toque.ui.tap

/** Valeurs brutes de la base moteur, trames émises/reçues, et commandes de la base simulée. */
class DiagnosticsScreen(a: MainActivity) : Screen(a) {
    override val title = tr("Diagnostic")
    private lateinit var table: TextView
    private lateinit var frames: TextView

    override fun build(): View {
        val root = Ui.horizontal(c, Gravity.TOP)
        root.setPadding(Ui.u(24), Ui.u(6), Ui.u(24), Ui.u(20))
        val left = Ui.card(c, 22f)
        table = Ui.text(c, "", 16f, Ui.TEXT).apply { typeface = Typeface.MONOSPACE; setLineSpacing(0f, 1.2f) }
        left.addView(Ui.scroll(c, table), Ui.lp(Ui.MATCH, Ui.MATCH))
        root.addView(left, LinearLayout.LayoutParams(0, Ui.MATCH, 1f).apply { rightMargin = Ui.u(16) })
        val right = Ui.vertical(c)
        val fcard = Ui.card(c, 22f)
        fcard.addView(Ui.text(c, tr("TRAMES"), 15f, Ui.TEXT2, Ui.MEDIUM))
        frames = Ui.text(c, "", 15f, Ui.COOL).apply { typeface = Typeface.MONOSPACE; setLineSpacing(0f, 1.25f) }
        fcard.addView(frames, Ui.lp(t = 8))
        right.addView(fcard)
        if (a.prefs.mode == Prefs.Mode.DEMO) {
            val sim = Ui.card(c, 22f)
            sim.addView(Ui.text(c, tr("BASE SIMULÉE"), 15f, Ui.TEXT2, Ui.MEDIUM))
            val r1 = Ui.horizontal(c)
            r1.addView(Ui.button(c, tr("Ouvrir couvercle"), Ui.Style.SECONDARY, Icon.Kind.LID, height = 54, textSize = 16f) { a.machine.simulate(lid = true) }, Ui.lp(Ui.WRAP, Ui.WRAP, r = 8))
            r1.addView(Ui.button(c, tr("Fermer"), Ui.Style.SECONDARY, height = 54, textSize = 16f) { a.machine.simulate(lid = false) })
            sim.addView(r1, Ui.lp(t = 10))
            val r2 = Ui.horizontal(c)
            r2.addView(Ui.button(c, tr("Erreur moteur"), Ui.Style.SECONDARY, Icon.Kind.WARNING, height = 54, textSize = 16f) { a.machine.simulate(error = 5) }, Ui.lp(Ui.WRAP, Ui.WRAP, r = 8))
            r2.addView(Ui.button(c, tr("Effacer"), Ui.Style.SECONDARY, height = 54, textSize = 16f) { a.machine.simulate(error = 0) })
            sim.addView(r2, Ui.lp(t = 10))
            right.addView(sim, Ui.lp(t = 14))
        }
        root.addView(right, LinearLayout.LayoutParams(Ui.u(420), Ui.MATCH))
        return root
    }

    override fun onSnapshot(s: Snapshot) {
        fun yn(b: Boolean) = if (b) tr("oui") else tr("non")
        table.text = buildString {
            append(tr("Liaison").padEnd(17)).append(s.link.label).append('\n')
            append(tr("Transport").padEnd(17)).append(s.transportName.ifEmpty { "—" }).append(if (s.transportUp) " (" + tr("ouvert") + ")" else " (" + tr("fermé") + ")").append('\n')
            append(tr("Âge échantillon").padEnd(17)).append(if (s.sampleAgeMs < 0) "—" else "${s.sampleAgeMs} ms").append('\n')
            append(tr("Alerte").padEnd(17)).append(s.faultMessage.ifEmpty { tr("aucune") }).append('\n')
            append(tr("Moteur / chauffe").padEnd(17)).append(yn(s.motorOn)).append(" / ").append(yn(s.heaterOn)).append('\n')
            append(tr("Régime").padEnd(17)).append(s.rpm).append(" ").append(tr("tr/min (niveau %d)", s.speedLevel)).append("\n")
            append(tr("Température").padEnd(17)).append(s.actualTempC).append(" ").append(tr("°C (consigne %d °C)", s.targetTempC)).append("\n")
            append(tr("Poids").padEnd(17)).append(s.weightG).append(" g · ").append(s.scaleState).append(if (s.scaleStable) " · " + tr("stable") else "").append('\n')
            append(tr("Couvercle ouvert").padEnd(17)).append(yn(s.lidOpen)).append('\n')
            append(tr("Bol détecté").padEnd(17)).append(yn(s.bowlDetected)).append('\n')
            append(tr("Erreur base").padEnd(17)).append(if (s.boardErrorCode == 0) tr("aucune") else "${s.boardErrorCode} · ${Mcc.boardErrorMessage(s.boardErrorCode)}").append('\n')
            append(tr("Firmware base").padEnd(17)).append(s.firmware).append('\n')
            append(tr("Programme").padEnd(17)).append(s.jobLabel.ifEmpty { "—" }).append(' ').append(s.jobState).append('\n')
            append(tr("Commande").padEnd(17)).append(s.wireOperation).append(" v").append(s.wireSpeed).append(" t").append(s.wireTempLevel).append('\n')
            append(tr("Trames TX/RX").padEnd(17)).append(s.txFrames).append(" / ").append(s.rxFrames).append(" · ").append(tr("invalides %d", s.invalidFrames))
        }
        frames.text = "TX " + s.txHex.ifEmpty { "—" } + "\n\nRX " + s.rxHex.ifEmpty { "—" }
    }
}

/** Journal de l'appli (démarrages, synchros, alertes, plantages). */
class LogScreen(a: MainActivity) : Screen(a) {
    override val title = tr("Journal")
    private lateinit var text: TextView
    private lateinit var scroll: ScrollView

    override fun build(): View {
        val root = Ui.vertical(c)
        root.setPadding(Ui.u(24), Ui.u(6), Ui.u(24), Ui.u(20))
        val card = Ui.card(c, 22f)
        text = Ui.text(c, "", 14f, Ui.TEXT2).apply { typeface = Typeface.MONOSPACE; setTextIsSelectable(true) }
        scroll = Ui.scroll(c, text)
        card.addView(scroll, Ui.lp(Ui.MATCH, Ui.MATCH))
        root.addView(card, LinearLayout.LayoutParams(Ui.MATCH, 0, 1f))
        val row = Ui.horizontal(c)
        row.addView(Ui.button(c, tr("Rafraîchir"), Ui.Style.SECONDARY, Icon.Kind.SYNC, height = 56) { load() }, Ui.lp(Ui.WRAP, Ui.WRAP, r = 10))
        row.addView(Ui.button(c, tr("Effacer"), Ui.Style.GHOST, height = 56) { a.app.log.clear(); a.machine.clearLog(); load() })
        root.addView(row, Ui.lp(t = 12))
        return root
    }

    /** Journal de l'interface et celui du pilote moteur (autre appli), mêlés dans l'ordre des heures. */
    private fun load() {
        val ui = a.app.log.read()
        text.text = ui.ifEmpty { tr("Journal vide.") }
        a.machine.readLog { pilot ->
            text.text = merge(ui, pilot).ifEmpty { tr("Journal vide.") }
            scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
        }
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun merge(a: String, b: String): String {
        val date = Regex("^(\\d\\d)/(\\d\\d) (\\d\\d:\\d\\d:\\d\\d) ")
        fun entries(t: String): List<Pair<String, String>> {
            val out = ArrayList<Pair<String, String>>()
            for (line in t.lines()) {
                if (line.isEmpty()) continue
                val m = date.find(line)
                if (m != null || out.isEmpty()) out += (m?.let { "${it.groupValues[2]}${it.groupValues[1]} ${it.groupValues[3]}" } ?: "") to line
                else out[out.size - 1] = out.last().first to out.last().second + "\n" + line
            }
            return out
        }
        return (entries(a) + entries(b)).sortedBy { it.first }.joinToString("\n") { it.second }
    }

    override fun onShow() = load()
}

/** Réglage du bouton rotatif : on tourne, l'appli retient les codes reçus. */
class KnobScreen(a: MainActivity) : Screen(a) {
    override val title = tr("Bouton rotatif")
    private lateinit var info: TextView
    private lateinit var last: TextView
    private var capture: String? = null

    override fun build(): View {
        val root = Ui.vertical(c, Gravity.CENTER_HORIZONTAL)
        root.setPadding(Ui.u(40), Ui.u(20), Ui.u(40), Ui.u(20))
        info = Ui.text(c, "", 20f, Ui.TEXT2).apply { gravity = Gravity.CENTER; setLineSpacing(0f, 1.2f) }
        root.addView(info, Ui.lp(Ui.MATCH, Ui.WRAP))
        last = Ui.text(c, "—", 60f, Ui.TEXT, Ui.THIN)
        root.addView(last, Ui.lp(Ui.WRAP, Ui.WRAP, t = 20))
        val row = Ui.horizontal(c, Gravity.CENTER)
        row.addView(Ui.button(c, tr("Tourner à gauche"), Ui.Style.SECONDARY, height = 60) { ask("left") }, Ui.lp(Ui.WRAP, Ui.WRAP, r = 10))
        row.addView(Ui.button(c, tr("Tourner à droite"), Ui.Style.SECONDARY, height = 60) { ask("right") }, Ui.lp(Ui.WRAP, Ui.WRAP, r = 10))
        row.addView(Ui.button(c, tr("Appuyer"), Ui.Style.SECONDARY, height = 60) { ask("press") }, Ui.lp(Ui.WRAP, Ui.WRAP, r = 10))
        row.addView(Ui.button(c, tr("Par défaut"), Ui.Style.GHOST, height = 60) {
            a.prefs.knobLeft = -1; a.prefs.knobRight = -1; a.prefs.knobPress = -1
            refresh()
        })
        root.addView(row, Ui.lp(t = 30))
        refresh()
        return root
    }

    private fun ask(which: String) {
        capture = which
        info.text = tr("Faites maintenant l'action « %s » sur le bouton du robot…", when (which) {
            "left" -> tr("tourner à gauche")
            "right" -> tr("tourner à droite")
            else -> tr("appuyer")
        })
        a.knobListener = { e -> onKey(e) }
    }

    private fun onKey(e: KeyEvent) {
        last.text = KeyEvent.keyCodeToString(e.keyCode).removePrefix("KEYCODE_")
        when (capture) {
            "left" -> a.prefs.knobLeft = e.keyCode
            "right" -> a.prefs.knobRight = e.keyCode
            "press" -> a.prefs.knobPress = e.keyCode
        }
        capture = null
        a.knobListener = null
        refresh()
    }

    private fun refresh() {
        fun name(k: Int, def: String) = if (k < 0) tr("%s (par défaut)", def) else KeyEvent.keyCodeToString(k).removePrefix("KEYCODE_")
        info.text = tr("Gauche : %s\nDroite : %s\nAppui : %s\n\nLes molettes (défilement) sont aussi reconnues automatiquement.",
            name(a.prefs.knobLeft, "DPAD_LEFT"), name(a.prefs.knobRight, "DPAD_RIGHT"), name(a.prefs.knobPress, "DPAD_CENTER"))
    }

    override fun onHide() {
        a.knobListener = null
    }

    override fun onKnob(delta: Int): Boolean {
        last.text = if (delta > 0) "→" else "←"
        return true
    }

    override fun onKnobPress(): Boolean {
        last.text = "●"
        return true
    }
}

/** Test de l'anneau lumineux de la molette : couleurs prédéfinies, cycle automatique et canaux manuels. */
class KnobLightTestScreen(a: MainActivity) : Screen(a) {
    override val title = tr("Anneau lumineux")

    private data class Preset(val label: String, val rgb: Rgb, val dotColor: Int)

    private val handler = Handler(Looper.getMainLooper())
    private val bars = ArrayList<SeekBar>()
    private val valViews = ArrayList<TextView>()
    private lateinit var status: TextView
    private lateinit var readout: TextView
    private lateinit var cycleBtnText: TextView

    private var current = Rgb.USUAL_WHITE
    private var updatingSliders = false
    private var cycling = false
    private var cycleIndex = 0
    private lateinit var presets: List<Preset>

    private val cycleStep = object : Runnable {
        override fun run() {
            if (!cycling) return
            val p = presets[cycleIndex % presets.size]
            cycleIndex++
            applyColour(p.rgb, p.label, fromCycle = true)
            handler.postDelayed(this, 1_500)
        }
    }

    override fun build(): View {
        presets = listOf(
            Preset(tr("Rouge"), KnobLight.rgbOf(app.toque.core.ring.RingColour.RED), 0xFFE53935.toInt()),
            Preset(tr("Orange"), KnobLight.rgbOf(app.toque.core.ring.RingColour.ORANGE), 0xFFF58220.toInt()),
            Preset(tr("Vert"), KnobLight.rgbOf(app.toque.core.ring.RingColour.GREEN), 0xFF2EC454.toInt()),
            Preset(tr("Cyan"), KnobLight.rgbOf(app.toque.core.ring.RingColour.CYAN), 0xFF00C4CC.toInt()),
            Preset(tr("Blanc"), Rgb.USUAL_WHITE, 0xFFF5F5F5.toInt()),
            Preset(tr("Veilleuse"), Rgb(0, 0, KnobLight.NIGHT_LEVEL), 0xFF9E9E9E.toInt()),
            Preset(tr("Éteinte"), Rgb(0, 0, 0), 0xFF2A2A2A.toInt()),
        )

        val root = Ui.horizontal(c, Gravity.TOP)
        root.setPadding(Ui.u(24), Ui.u(6), Ui.u(24), Ui.u(20))

        // Colonne gauche : couleurs prédéfinies et cycle automatique
        val left = Ui.card(c, 22f)
        left.addView(Ui.label(c, tr("Couleurs prédéfinies")))
        left.addView(Ui.text(c, tr("Appuyez sur une couleur ou ajustez chaque LED pour tester l'anneau."), 15f, Ui.TEXT2), Ui.lp(t = 6, b = 14))

        val rows = presets.chunked(2)
        for (group in rows) {
            val row = Ui.horizontal(c)
            for ((i, p) in group.withIndex()) {
                val btn = presetButton(p)
                row.addView(btn, LinearLayout.LayoutParams(0, Ui.WRAP, 1f).apply {
                    if (i == 0) rightMargin = Ui.u(10)
                })
            }
            if (group.size == 1) row.addView(View(c), LinearLayout.LayoutParams(0, 0, 1f))
            left.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP, b = 10))
        }

        left.addView(Ui.spacer(c, h = 8, weight = 1f))

        val actions = Ui.horizontal(c)
        val cycleBtn = Ui.button(c, tr("Tout tester"), Ui.Style.PRIMARY, Icon.Kind.PLAY, height = 56, textSize = 17f) {
            if (cycling) stopCycle() else startCycle()
        }
        cycleBtnText = (0 until cycleBtn.childCount).map { cycleBtn.getChildAt(it) }.filterIsInstance<TextView>().first()
        actions.addView(cycleBtn, Ui.lp(Ui.WRAP, Ui.WRAP, r = 10))
        actions.addView(Ui.button(c, tr("Rétablir"), Ui.Style.GHOST, height = 56, textSize = 17f) {
            stopCycle()
            KnobLight.endPreview()
            a.refreshKnob()
            status.setTextColor(Ui.TEXT2)
            status.text = tr("En attente d'un essai")
        })
        left.addView(actions, Ui.lp(t = 12))
        root.addView(left, LinearLayout.LayoutParams(0, Ui.MATCH, 1.05f).apply { rightMargin = Ui.u(16) })

        // Colonne droite : réglage manuel des 3 canaux + retour d'état
        val right = Ui.card(c, 22f)
        right.addView(Ui.label(c, tr("Canaux manuels (0–79)")))

        bars.clear()
        valViews.clear()
        val channels = listOf(
            Triple(tr("Rouge"), 0xFFE53935.toInt(), current.red),
            Triple(tr("Vert"), 0xFF2EC454.toInt(), current.green),
            Triple(tr("Blanc (blue)"), 0xFFE0E0E0.toInt(), current.white),
        )
        for ((idx, ch) in channels.withIndex()) {
            right.addView(channelRow(idx, ch.first, ch.second, ch.third), Ui.lp(Ui.MATCH, Ui.WRAP, t = 16))
        }

        right.addView(Ui.spacer(c, h = 8, weight = 1f))

        val box = Ui.vertical(c)
        box.background = Ui.round(Ui.SURFACE2, 16f, Ui.STROKE, 1f)
        box.setPadding(Ui.u(16), Ui.u(12), Ui.u(16), Ui.u(12))
        readout = Ui.text(c, formatRgb(current), 20f, Ui.TEXT, Ui.MEDIUM).apply { typeface = Typeface.MONOSPACE }
        status = Ui.text(c, tr("En attente d'un essai"), 15f, Ui.TEXT2)
        box.addView(readout)
        box.addView(status, Ui.lp(t = 4))
        right.addView(box, Ui.lp(Ui.MATCH, Ui.WRAP, t = 14))

        root.addView(right, LinearLayout.LayoutParams(0, Ui.MATCH, 0.95f))
        return root
    }

    private fun presetButton(p: Preset): LinearLayout {
        val btn = Ui.horizontal(c, Gravity.CENTER_VERTICAL)
        btn.minimumHeight = Ui.u(62)
        btn.setPadding(Ui.u(16), Ui.u(10), Ui.u(16), Ui.u(10))
        btn.background = Ui.pressable(Ui.round(Ui.SURFACE2, 16f, Ui.STROKE, 1f), 16f)
        val dot = View(c).apply {
            background = Ui.round(p.dotColor, 11f, Color.argb(90, 128, 128, 128), 1.5f)
        }
        btn.addView(dot, LinearLayout.LayoutParams(Ui.u(22), Ui.u(22)).apply { rightMargin = Ui.u(12) })
        val col = Ui.vertical(c)
        col.addView(Ui.text(c, p.label, 17f, Ui.TEXT, Ui.MEDIUM))
        col.addView(Ui.text(c, "${p.rgb.red} · ${p.rgb.green} · ${p.rgb.white}", 13f, Ui.TEXT3).apply { typeface = Typeface.MONOSPACE })
        btn.addView(col, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        btn.isClickable = true
        btn.tap {
            stopCycle()
            applyColour(p.rgb, p.label)
        }
        return btn
    }

    private fun channelRow(index: Int, name: String, dotColor: Int, initial: Int): LinearLayout {
        val box = Ui.vertical(c)
        val head = Ui.horizontal(c)
        val dot = View(c).apply {
            background = Ui.round(dotColor, 8f, Color.argb(90, 128, 128, 128), 1f)
        }
        head.addView(dot, LinearLayout.LayoutParams(Ui.u(16), Ui.u(16)).apply { rightMargin = Ui.u(10) })
        head.addView(Ui.text(c, name, 17f, Ui.TEXT, Ui.MEDIUM), LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        val valView = Ui.text(c, initial.toString(), 18f, Ui.TEXT, Ui.MEDIUM).apply { typeface = Typeface.MONOSPACE }
        head.addView(valView)
        box.addView(head)

        val ctrl = Ui.horizontal(c)
        val bar = SeekBar(c).apply {
            max = Rgb.MAX
            progress = initial
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    valView.text = p.toString()
                    if (!updatingSliders && fromUser) {
                        stopCycle()
                        applyFromSliders()
                    }
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        fun step(delta: Int) {
            stopCycle()
            val next = (bar.progress + delta).coerceIn(0, Rgb.MAX)
            updatingSliders = true
            bar.progress = next
            valView.text = next.toString()
            updatingSliders = false
            applyFromSliders()
        }
        ctrl.addView(Ui.button(c, "−", Ui.Style.SECONDARY, height = 44, textSize = 20f) { step(-5) }, Ui.lp(Ui.WRAP, Ui.WRAP, r = 8))
        ctrl.addView(bar, LinearLayout.LayoutParams(0, Ui.WRAP, 1f))
        ctrl.addView(Ui.button(c, "+", Ui.Style.SECONDARY, height = 44, textSize = 20f) { step(5) }, Ui.lp(Ui.WRAP, Ui.WRAP, l = 8))
        box.addView(ctrl, Ui.lp(Ui.MATCH, Ui.WRAP, t = 8))

        bars += bar
        valViews += valView
        return box
    }

    private fun applyFromSliders() {
        val rgb = Rgb(bars[0].progress, bars[1].progress, bars[2].progress)
        applyColour(rgb, formatRgb(rgb))
    }

    private fun applyColour(rgb: Rgb, label: String, fromCycle: Boolean = false) {
        current = rgb
        updatingSliders = true
        bars[0].progress = rgb.red
        bars[1].progress = rgb.green
        bars[2].progress = rgb.white
        valViews[0].text = rgb.red.toString()
        valViews[1].text = rgb.green.toString()
        valViews[2].text = rgb.white.toString()
        updatingSliders = false
        readout.text = formatRgb(rgb)

        KnobLight.preview(rgb) { ok ->
            handler.post {
                if (ok) {
                    status.setTextColor(Ui.OK)
                    status.text = if (KnobLight.usingDirectAccess) {
                        tr("Appliqué : %s (accès direct)", label)
                    } else {
                        tr("Appliqué : %s (root)", label)
                    }
                } else {
                    status.setTextColor(Ui.DANGER)
                    status.text = tr("Échec d'écriture sur les LED de l'anneau")
                    if (fromCycle) stopCycle()
                }
            }
        }
    }

    private fun startCycle() {
        cycling = true
        cycleIndex = 0
        cycleBtnText.text = tr("Arrêter le test")
        handler.removeCallbacks(cycleStep)
        handler.post(cycleStep)
    }

    private fun stopCycle() {
        if (!cycling) return
        cycling = false
        handler.removeCallbacks(cycleStep)
        cycleBtnText.text = tr("Tout tester")
    }

    private fun formatRgb(rgb: Rgb) = "R ${rgb.red} · G ${rgb.green} · B ${rgb.white}"

    override fun onHide() {
        stopCycle()
        KnobLight.endPreview()
        a.refreshKnob()
    }
}
