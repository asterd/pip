package app.pip

import app.pip.Body.Kind.BISCUIT
import app.pip.Body.Kind.CORN
import app.pip.Body.Kind.CUSHION
import app.pip.Body.Kind.JELLY
import app.pip.Body.Kind.RAFT
import app.pip.Body.Kind.WOOD
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Cosa fa Pip quando lo si tocca in volo. */
enum class Power { PUFF, TRIO, DASH, SLAM }

/** I castelli di "Lancia Pip", costruiti a mano: quattro mondi da sei. Misure in metri, centro in (0, 0), si tira da z positivo. */
class Castles(private val out: MutableList<Body>, private val spin: Float = 0f) {
    /** Tiri a disposizione, in ordine, e con quanti si prendono tre stelle. */
    class Plan(val powers: String, val par: Int, val star: FloatArray? = null, val make: Castles.() -> Unit)

    private var tint = 0
    private fun add(kind: Body.Kind, x: Float, y: Float, z: Float, hx: Float, hy: Float, hz: Float, turn: Float = 0f): Body {
        val c = cos(spin); val s = sin(spin); return Body(kind, x * c + z * s, y, -x * s + z * c, hx, hy, hz, spin + turn, tint++ % 5).also { out += it }
    }
    /** Batuffolo appoggiato a quota [y]; col guscio regge un colpo in più. */
    private fun fluff(x: Float, y: Float, z: Float, armor: Int = 0) = add(Body.Kind.FLUFF, x, y + Sling.FLUFF, z, Sling.FLUFF, Sling.FLUFF, Sling.FLUFF).also { it.armor = armor }
    private fun cube(x: Float, y: Float, z: Float, kind: Body.Kind = CUSHION, turn: Float = 0f, s: Float = .5f) = add(kind, x, y + s, z, s, s, s, turn)
    private fun pile(x: Float, z: Float, n: Int, kind: Body.Kind = CUSHION, s: Float = .5f) { for (i in 0 until n) cube(x, i * 2 * s, z, kind, s = s) }
    private fun post(x: Float, y: Float, z: Float, h: Float, kind: Body.Kind = BISCUIT, w: Float = .26f) = add(kind, x, y + h / 2, z, w, h / 2, w)
    private fun slab(x: Float, y: Float, z: Float, hx: Float, hz: Float, kind: Body.Kind = CUSHION, turn: Float = 0f, t: Float = .15f) = add(kind, x, y + t, z, hx, t, hz, turn)
    /** Lastra in piedi: sottile lungo z, da girare con [turn]. */
    private fun pane(x: Float, y: Float, z: Float, w: Float, h: Float, turn: Float = 0f, kind: Body.Kind = BISCUIT) = add(kind, x, y + h / 2, z, w / 2, h / 2, .17f, turn)
    private fun gate(x: Float, y: Float, z: Float, w: Float = .95f, h: Float = 1.6f, turn: Float = 0f, top: Body.Kind = CUSHION) { val c = cos(turn); val s = sin(turn); for (k in -1..1 step 2) add(BISCUIT, x + k * c * w, y + h / 2, z - k * s * w, .26f, h / 2, .4f, turn); slab(x, y + h, z, w + .4f, .5f, top, turn) }
    private fun table(x: Float, y: Float, z: Float, w: Float, h: Float, leg: Body.Kind = BISCUIT, top: Body.Kind = CUSHION) { for (k in 0..3) post(x + if (k and 1 == 0) w else -w, y, z + if (k and 2 == 0) w else -w, h, leg); slab(x, y + h, z, w + .38f, w + .38f, top) }
    private fun bricks(x: Float, z: Float, w: Int, h: Int, turn: Float = 0f, kind: Body.Kind = BISCUIT) { val c = cos(turn); val s = sin(turn); for (r in 0 until h) for (i in 0 until w - r % 2) { val d = (i - (w - r % 2 - 1) / 2f) * 1.23f; add(kind, x + d * c, .35f + r * .7f, z - d * s, .6f, .35f, .36f, turn) } }
    /** Piattaforma appesa a un palloncino: scoppiato quello, viene giù con tutto ciò che porta. */
    private fun raft(x: Float, y: Float, z: Float, hx: Float, hz: Float, up: Float = 2.6f) { val b = add(Body.Kind.BALLOON, x, y + up, z, .62f, .62f, .62f).also { it.held = true }; slab(x, y, z, hx, hz, RAFT, t = .18f).also { it.held = true; it.tie = b } }
    private fun pad(x: Float, z: Float) = add(Body.Kind.PAD, x, .14f, z, .95f, .14f, .95f)
    /** Pala girevole: orizzontale come una giostra, oppure in piedi come un mulino. */
    private fun mill(x: Float, y: Float, z: Float, len: Float, speed: Float, upright: Boolean) = add(WOOD, x, y, z, len, .17f, if (upright) .14f else .17f).also { if (upright) { it.wx = speed * sin(spin); it.wz = speed * cos(spin) } else it.wy = speed }
    private fun around(n: Int, r: Float, from: Float = 0f, put: (Float, Float, Float) -> Unit) { for (i in 0 until n) { val a = from + i * 2 * PI.toFloat() / n; put(sin(a) * r, cos(a) * r, a) } }

    companion object {
        const val COUNT = 24; const val WORLD = 6
        fun plan(level: Int) = plans[(level - 1).coerceIn(plans.indices)]

        private val plans = listOf(
            // ---- 1. Il prato dei cuscini ----
            Plan("PPP", 1) { pile(0f, 0f, 3); fluff(0f, 3f, 0f); cube(1.5f, 0f, -.3f); fluff(1.5f, 1f, -.3f) },
            Plan("PPP", 1) { gate(0f, 0f, 0f); fluff(0f, 0f, 0f); fluff(0f, 1.9f, 0f); pile(-2.3f, -.4f, 2, JELLY); fluff(-2.3f, 2f, -.4f) },
            Plan("PPPP", 2, floatArrayOf(-2.6f, 3.4f, 1.5f)) { for (i in 0..2) { pile(-2.2f + i * 1.5f, -i * .5f, i + 1, if (i == 1) JELLY else CUSHION); fluff(-2.2f + i * 1.5f, i + 1f, -i * .5f) }; gate(2.6f, 0f, -1f, .75f, 1.3f); fluff(2.6f, 0f, -1f) },
            Plan("PPPP", 2) { bricks(0f, 1.5f, 4, 4); pile(-1.3f, -.6f, 1); fluff(-1.3f, 1f, -.6f); pile(1.3f, -.6f, 1); fluff(1.3f, 1f, -.6f); fluff(0f, 0f, -1.2f) },
            Plan("PPPP", 2, floatArrayOf(2.3f, 4.2f, 2f)) { table(0f, 0f, 0f, 1.05f, 1.6f); fluff(0f, 0f, 0f); for (k in 0..3) cube(if (k and 1 == 0) .9f else -.9f, 1.9f, if (k and 2 == 0) .9f else -.9f, JELLY, s = .42f); slab(0f, 2.74f, 0f, 1.35f, 1.35f); fluff(0f, 1.9f, 0f); cube(0f, 3.04f, 0f, s = .4f); fluff(0f, 3.84f, 0f); gate(-2.7f, 0f, .2f, .7f, 1.2f, .5f); fluff(-2.7f, 1.5f, .2f) },
            Plan("PPPP", 2, floatArrayOf(0f, 5.2f, 3f)) {
                for (k in 0..3) { val x = if (k and 1 == 0) 1.9f else -1.9f; val z = if (k and 2 == 0) 1.9f else -1.9f; pile(x, z, 3, if (k == 0 || k == 3) CUSHION else JELLY); if (k != 1) fluff(x, 3f, z) }
                bricks(0f, 2f, 2, 2); table(0f, 0f, 0f, .75f, 1.7f); cube(0f, 2f, 0f, BISCUIT, s = .42f); fluff(0f, 2.84f, 0f, 1); fluff(0f, 0f, 0f)
            },
            // ---- 2. La pasticceria: biscotti che si spezzano ----
            Plan("TT", 1) { for (i in -1..1) { for (k in 0..1) post(i * 2.1f + (k - .5f) * .8f, 0f, 0f, 1.7f, w = .2f); slab(i * 2.1f, 1.7f, 0f, .75f, .45f, BISCUIT); fluff(i * 2.1f, 2f, 0f) } },
            Plan("PTT", 2, floatArrayOf(-2f, 4.6f, 1f)) { for (i in 0..6) for (k in -1..1 step 2) { val a = i % 2 == 0; add(if (i == 3) JELLY else BISCUIT, if (a) 0f else k * .72f, .24f + i * .48f, if (a) k * .72f else 0f, if (a) 1.1f else .28f, .24f, if (a) .28f else 1.1f) }; slab(0f, 3.36f, 0f, .7f, .7f); fluff(0f, 3.66f, 0f); fluff(0f, .0f, 0f); pile(-2.7f, .3f, 1, JELLY); fluff(-2.7f, 1f, .3f); pile(2.7f, .3f, 1, JELLY); fluff(2.7f, 1f, .3f) },
            Plan("TPT", 2) { around(5, 2.1f) { x, z, a -> gate(x, 0f, z, .7f, 1.7f, a, BISCUIT); if (a < 1.5f || a > 4.5f) fluff(x, 2f, z) }; pile(0f, 0f, 2); fluff(0f, 2f, 0f, 1) },
            Plan("TPT", 2, floatArrayOf(1.6f, 4.6f, 1.6f)) { for (f in 0..1) { val y = f * 1.75f; for (k in -1..1) post(k * 1.75f, y, -.55f, 1.45f, w = .2f); for (k in -1..1) post(k * 1.75f, y, .55f, 1.45f, w = .2f); slab(-.98f, y + 1.45f, 0f, .95f, .8f, if (f == 0) CUSHION else JELLY); slab(.98f, y + 1.45f, 0f, .95f, .8f, if (f == 0) CUSHION else JELLY); fluff(-.87f, y, 0f); fluff(.87f, y, 0f); if (f == 0) for (k in -1..1 step 2) pane(k * .87f, 0f, 1.02f, 1.5f, 1.35f) }; fluff(0f, 3.5f, 0f) },
            Plan("PTPT", 2, floatArrayOf(0f, 5.4f, 1.8f)) { around(7, 1.75f) { x, z, a -> cube(x, 0f, z, if (z > 0) BISCUIT else CUSHION, a, .45f) }; slab(0f, .9f, 0f, 2f, 2f, CUSHION); around(4, 1.05f, .785f) { x, z, a -> cube(x, 1.2f, z, JELLY, a, .4f) }; slab(0f, 2f, 0f, 1.3f, 1.3f, BISCUIT); cube(0f, 2.3f, 0f, s = .42f); fluff(0f, 3.14f, 0f, 1); around(4, 1.6f) { x, z, a -> if (a < 4) fluff(x, 1.2f, z) }; fluff(0f, 0f, 0f) },
            Plan("TPT", 2) { for (i in 0..3) { val x = if (i == 0) -2.42f else if (i == 3) 2.42f else -2.7f + i * 1.8f; post(x, 0f, .3f, 2.1f, w = .24f); post(x, 0f, -.3f, 2.1f, w = .24f) }; for (i in 0..2) { slab(-1.8f + i * 1.8f, 2.1f, 0f, .88f, .62f, BISCUIT); fluff(-1.8f + i * 1.8f, 2.4f, 0f) }; for (i in 0..1) { cube(-1.66f + i * 3.32f, 0f, 0f, JELLY, s = .4f); fluff(-1.66f + i * 3.32f, .8f, 0f) } },
            // ---- 3. Il luna park: esplosioni e giostre ----
            Plan("DDD", 1) { for (i in 0..2) { pane(-.62f, 0f, 1.8f - i * 1.6f, 1.2f, 1.7f); pane(.62f, 0f, 1.8f - i * 1.6f, 1.2f, 1.7f); slab(0f, 1.7f, 1.8f - i * 1.6f, 1.3f, .4f, CUSHION) }; for (i in 0..2) fluff(0f, 0f, 1f - i * 1.6f) },
            Plan("PDP", 2, floatArrayOf(-2.1f, 3.4f, 1.6f)) { for (i in 0..8) { val a = -1.9f + i * .42f; pane(sin(a) * 2.6f, 0f, cos(a) * 2.6f, .9f, 1.7f, a + 1.571f, if (i % 2 == 0) BISCUIT else CUSHION) }; cube(2.45f, 0f, -1.75f, s = .42f); fluff(2.45f, .84f, -1.75f); pile(0f, -.6f, 2, JELLY); fluff(0f, 2f, -.6f); fluff(-1.3f, 0f, .3f) },
            Plan("PD", 1) { cube(0f, 0f, 0f, CORN); slab(0f, 1f, 0f, 1.5f, .7f, BISCUIT); pile(-1.05f, 0f, 1, BISCUIT); pile(1.05f, 0f, 1, BISCUIT); for (k in -1..1 step 2) { cube(k * .95f, 1.3f, 0f, s = .45f); fluff(k * .95f, 2.2f, 0f) }; cube(0f, 1.3f, 0f, JELLY, s = .4f); fluff(0f, 2.1f, 0f, 1); fluff(0f, 0f, -1.7f) },
            Plan("DP", 1, floatArrayOf(0f, 4.4f, 0f)) { around(5, 2.35f, .3f) { x, z, a -> cube(x, 0f, z, CORN, a, .42f); cube(x, .84f, z, if (a < 3) CUSHION else JELLY, a, .42f); fluff(x, 1.68f, z) }; table(0f, 0f, 0f, .62f, 1.5f); fluff(0f, 1.8f, 0f) },
            Plan("PDPT", 2) { mill(0f, 2.55f, 0f, 2.9f, 1.5f, false); pile(0f, 0f, 2, CUSHION, .56f); around(4, 1.75f, .785f) { x, z, a -> post(x, 0f, z, 1.5f, w = .3f); fluff(x, 1.5f, z, if (a > 3) 1 else 0) }; cube(0f, 0f, -2.6f, CORN); fluff(0f, 1f, -2.6f) },
            Plan("PDT", 2, floatArrayOf(0f, 6f, 1.6f)) { pad(0f, 3.1f); pad(-3f, 2.3f); pad(3f, 2.3f); for (i in -1..1) { val z = if (i == 0) -1.4f else -.3f; for (k in 0..2) cube(i * 2f, k * 1.24f, z, if (k == 1) JELLY else CUSHION, s = .62f); fluff(i * 2f, 3.72f, z) }; bricks(0f, .9f, 3, 2); fluff(0f, 0f, 0f) },
            // ---- 4. I castelli in aria ----
            Plan("SS", 1) { for (k in 0..1) { val x = -1.6f + k * 3.2f; for (d in 0..3) { val a = d * 1.571f; pane(x + sin(a) * .82f, 0f, cos(a) * .82f, 1.24f, 1.9f, a) }; fluff(x, 0f, 0f) }; slab(0f, 0f, 0f, .5f, .5f, JELLY, t = .5f); fluff(0f, 1f, 0f) },
            Plan("PSD", 2) { raft(0f, 2.6f, 0f, 1.7f, 1f); for (i in -1..1) fluff(i * 1.1f, 2.96f, 0f); cube(0f, 0f, 0f, s = .45f); fluff(-1.6f, 0f, 0f); fluff(1.6f, 0f, 0f) },
            Plan("DPS", 2, floatArrayOf(0f, 5.2f, .6f)) { raft(-1.9f, 1.7f, 0f, .95f, .95f, 2.4f); raft(1.9f, 1.7f, 0f, .95f, .95f, 2.4f); slab(0f, 2.06f, 0f, 1.9f, .45f, BISCUIT); fluff(0f, 2.36f, 0f, 1); cube(-2.3f, 2.06f, 0f, JELLY, s = .3f); cube(2.3f, 2.06f, 0f, JELLY, s = .3f); fluff(-2.3f, 2.66f, 0f); fluff(2.3f, 2.66f, 0f); cube(0f, 0f, -.4f, CORN); fluff(0f, 1f, -.4f) },
            Plan("DPDS", 2) { mill(0f, 2.3f, 1.7f, 2f, 1.4f, true); pile(-1.1f, -.6f, 3); fluff(-1.1f, 3f, -.6f); pile(1.1f, -.6f, 3, JELLY); fluff(1.1f, 3f, -.6f); slab(0f, 0f, -.6f, .5f, .5f, BISCUIT, t = .4f); fluff(0f, .8f, -.6f, 1); raft(0f, 4.4f, -.8f, .9f, .8f, 1.8f); fluff(0f, 4.76f, -.8f) },
            Plan("SDP", 2, floatArrayOf(2.4f, 4.4f, 2.4f)) { for (k in 0..3) { val a = k * 1.571f; bricks(sin(a) * 2.6f, cos(a) * 2.6f, 3, 3, a) }; for (k in 0..3) { val a = .785f + k * 1.571f; pile(sin(a) * 3.5f, cos(a) * 3.5f, 3, if (k % 2 == 0) CUSHION else JELLY); if (k % 2 == 0) fluff(sin(a) * 3.5f, 3f, cos(a) * 3.5f) }; cube(0f, 0f, 0f, CORN); fluff(0f, 1f, 0f, 1); fluff(-1.2f, 0f, .4f); fluff(1.2f, 0f, .4f) },
            Plan("PDTSP", 3, floatArrayOf(1.5f, 5.4f, 1.2f)) {
                for (k in 0..3) { val x = if (k and 1 == 0) 2.7f else -2.7f; val z = if (k and 2 == 0) 1.6f else -1.6f; pile(x, z, 3, if (k % 3 == 0) CUSHION else JELLY, .55f); fluff(x, 3.3f, z) }
                gate(0f, 0f, 1.7f, 1.05f, 1.9f, 0f, BISCUIT); table(0f, 0f, -.4f, 1.05f, 1.7f); cube(0f, 0f, -.4f, CORN, s = .45f); table(0f, 2f, -.4f, .8f, 1.3f, CUSHION, JELLY); fluff(0f, 2f, -.4f); cube(0f, 3.6f, -.4f, BISCUIT, s = .42f); fluff(0f, 4.44f, -.4f, 1); raft(0f, 2.9f, 2.5f, .9f, .6f, 1.7f); fluff(0f, 3.26f, 2.5f)
            })
    }
}
