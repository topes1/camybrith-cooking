package app.toque.ui

import app.toque.core.machine.RootShell
import app.toque.core.ring.KnobRing
import app.toque.core.ring.Rgb
import app.toque.core.ring.RingColour
import app.toque.core.ring.RingLeds
import java.io.File
import java.util.concurrent.Executors

/**
 * Repris de Toque (Wuki60/MrCuisineVibeConnect, licence MIT).
 *
 * Anneau de la molette : code couleur (voir [RingColour]) et lumière pendant la veille (une
 * veilleuse blanche, faible et fixe, ou éteinte), tous deux tenus par un seul [KnobRing].
 *
 * L'anneau a trois LED, vues par Android sous /sys/class/leds : « red » (rouge), « green » (vert)
 * et « blue », qui allume en fait du blanc (pas de LED bleue). L'intensité va de 1 à 79 (puis
 * repart de très faible à 80 et à 160). Une intensité fixe est tenue sans défaut ; des changements
 * fréquents (une respiration) rendent l'anneau irrégulier au bout d'un cycle : on n'écrit donc que
 * quand la couleur à montrer change, et la veille est une veilleuse plutôt qu'une respiration.
 *
 * Le blanc du robot est noté dans [SAVED] tant que l'anneau montre autre chose : si Toque s'arrête
 * entre-temps, il le retrouve au démarrage suivant.
 */
object KnobLight {
    private const val LEDS = "/sys/class/leds"
    private const val SAVED = "/data/local/tmp/camybrith-knob-light.saved"
    const val NIGHT_LEVEL = 3

    private val ORANGE_R818 = Rgb(79, 5, 0)

    /** Journal de l'appli (posé par l'activité). */
    @Volatile var log: (String) -> Unit = {}

    /** Fichier de sauvegarde local utilisé en accès direct sans root (posé par l'activité). */
    @Volatile var savedFile: File? = null

    /** Vrai sur Allwinner R818 (étalonnage spécifique de l'orange : vert à 5 au lieu de 30). */
    @Volatile var isR818: Boolean = false

    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "camybrith-molette").apply { isDaemon = true } }
    private val ring = KnobRing(
        RootLeds,
        colourOf = { c -> if (c == RingColour.ORANGE && isR818) ORANGE_R818 else c.rgb },
        log = { m -> log(m) },
    )
    @Volatile private var dimmed = false
    @Volatile private var previewing = false
    private var previewRestore: Rgb? = null
    /** Dernière demande du code couleur transmise ([UNSET] : aucune ; null : code couleur coupé). */
    private var requested: Any? = UNSET
    private object UNSET

    /** Couleur RGB appliquée pour [c] sur ce robot. */
    fun rgbOf(c: RingColour): Rgb = if (c == RingColour.ORANGE && isR818) ORANGE_R818 else c.rgb ?: Rgb.USUAL_WHITE

    /** Vrai si l'anneau est piloté par accès direct aux fichiers sysfs (sans root). */
    val usingDirectAccess: Boolean get() = RootLeds.direct

    /** Code couleur : [colour], ou null s'il est coupé. Appelée à chaque instantané ; n'agit qu'au changement. */
    fun show(colour: RingColour?) {
        if (requested === colour) return
        requested = colour
        if (previewing) return
        worker.execute { ring.show(colour) }
    }

    /** Aperçu direct d'une couleur (écran de test) ; suspend les mises à jour automatiques jusqu'à [endPreview]. */
    fun preview(colour: Rgb, onDone: ((Boolean) -> Unit)? = null) {
        previewing = true
        worker.execute {
            val base = previewRestore ?: (RootLeds.read()?.takeIf { it.valid } ?: Rgb.USUAL_WHITE).also { previewRestore = it }
            val ok = RootLeds.write(colour, base)
            onDone?.invoke(ok)
        }
    }

    /** Quitte le mode aperçu et remet l'anneau sur son état normal. */
    fun endPreview() {
        if (!previewing) return
        previewing = false
        val current = requested
        worker.execute {
            val restore = previewRestore ?: Rgb.USUAL_WHITE
            previewRestore = null
            RootLeds.write(restore, null)
            ring.release()
            if (current !== UNSET) ring.show(current as RingColour?)
        }
    }

    /** [level] : intensité du blanc pendant la veille ([NIGHT_LEVEL] en veilleuse, 0 pour éteindre). */
    fun start(level: Int) {
        if (dimmed) return
        dimmed = true
        worker.execute { ring.standby(level) }
    }

    fun stop() {
        if (!dimmed) return
        dimmed = false
        worker.execute { ring.wake() }
    }

    /** Toque rend l'écran (appli d'origine, Toque masqué) : l'anneau reprend le blanc du robot. */
    fun release() {
        previewing = false
        previewRestore = null
        requested = UNSET
        dimmed = false
        worker.execute { ring.release() }
    }

    private object RootLeds : RingLeds {
        private val ledFiles = listOf("red", "green", "blue").map { File("$LEDS/$it/brightness") }
        @Volatile var direct = false

        private fun parse(s: String): Rgb? {
            val n = s.trim().split(Regex("\\s+")).map { it.toIntOrNull() ?: return null }
            return if (n.size == 3) Rgb(n[0], n[1], n[2]) else null
        }

        private fun canAccessDirectly(): Boolean = ledFiles.all { it.canRead() && it.canWrite() }

        private fun readDirect(): Rgb? = try {
            val sf = savedFile
            if (sf != null && sf.isFile) {
                parse(sf.readText())
            } else {
                val n = ledFiles.map { it.readText().trim().toIntOrNull() ?: return null }
                val rgb = Rgb(n[0], n[1], n[2])
                // Sur R818 démarré directement sur Camybrith, les LED démarrent éteintes (0 0 0) :
                // reprendre le blanc habituel plutôt que de garder l'anneau éteint au repos.
                if (rgb == Rgb(0, 0, 0)) Rgb.USUAL_WHITE else rgb
            }
        } catch (_: Exception) {
            null
        }

        private fun writeDirect(colour: Rgb, restore: Rgb?): Boolean = try {
            savedFile?.let { sf ->
                if (restore != null) sf.writeText(restore.toString())
                else if (sf.exists()) sf.delete()
            }
            ledFiles[0].writeText("${colour.red}\n")
            ledFiles[1].writeText("${colour.green}\n")
            ledFiles[2].writeText("${colour.white}\n")
            true
        } catch (_: Exception) {
            false
        }

        override fun read(): Rgb? {
            if (!direct) {
                val r = RootShell.run(
                    """
                    L=$LEDS
                    for c in red green blue; do [ -w ${'$'}L/${'$'}c/brightness ] || exit 3; done
                    if [ -f $SAVED ]; then cat $SAVED
                    else echo "${'$'}(cat ${'$'}L/red/brightness) ${'$'}(cat ${'$'}L/green/brightness) ${'$'}(cat ${'$'}L/blue/brightness)"
                    fi
                    """.trimIndent(),
                    8_000,
                )
                if (r.ok) return parse(r.out)
            }
            if (canAccessDirectly()) {
                direct = true
                return readDirect()
            }
            return null
        }

        override fun write(colour: Rgb, restore: Rgb?): Boolean {
            if (!colour.valid || (restore != null && !restore.valid)) return false
            if (direct) return writeDirect(colour, restore)
            val note = if (restore != null) "echo \"$restore\" > $SAVED" else "rm -f $SAVED"
            val r = RootShell.run(
                """
                L=$LEDS
                $note && echo ${colour.red} > ${'$'}L/red/brightness && echo ${colour.green} > ${'$'}L/green/brightness && echo ${colour.white} > ${'$'}L/blue/brightness
                """.trimIndent(),
                8_000,
            )
            if (r.ok) return true
            if (canAccessDirectly()) {
                direct = true
                return writeDirect(colour, restore)
            }
            return false
        }
    }
}
