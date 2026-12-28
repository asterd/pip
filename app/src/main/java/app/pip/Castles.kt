package app.pip

import app.pip.Body.Kind.BISCUIT
import app.pip.Body.Kind.CANDY
import app.pip.Body.Kind.CHOCO
import app.pip.Body.Kind.CORN
import app.pip.Body.Kind.CUSHION
import app.pip.Body.Kind.ISLE
import app.pip.Body.Kind.JELLY
import app.pip.Cast.CACTUS
import app.pip.Cast.CLOCK
import app.pip.Cast.CLOUD
import app.pip.Cast.FLUFF
import app.pip.Cast.GHOST
import app.pip.Cast.ONION
import app.pip.Cast.PUDDING
import app.pip.Cast.SHROOM
import app.pip.Cast.SNAIL

/** Le costruzioni di "Lancia Pip", fatte a mano: quattro mondi da sei. In metri: terra a y = 0, fionda a sinistra, si costruisce fra 11 e 22. */
class Castles(private val out: MutableList<Body>, private val fans: MutableList<Sling.Fan>) {
    /** Tiri in ordine (P gonfia, T trio, D scatto, S picchiata, B botto, M molla) e con quanti si prendono tre stelle. */
    class Plan(val powers: String, val par: Int, val star: FloatArray? = null, val make: Castles.() -> Unit)
    private var tint = 0
    private fun add(k: Body.Kind, x: Float, y: Float, hx: Float, hy: Float) = Body(k, x, y, hx, hy, false, tint++ % 5).also { out += it }
    /** Quadrato appoggiato a quota [y]. */
    private fun box(x: Float, y: Float, k: Body.Kind = CUSHION, s: Float = .5f) = add(k, x, y + s, s, s)
    private fun pile(x: Float, y: Float, n: Int, k: Body.Kind = CUSHION, s: Float = .5f) { for (i in 0 until n) box(x, y + i * 2 * s, k, s) }
    private fun post(x: Float, y: Float, h: Float, k: Body.Kind = BISCUIT, w: Float = .2f) = add(k, x, y + h / 2, w, h / 2)
    private fun beam(x: Float, y: Float, half: Float, k: Body.Kind = CUSHION, t: Float = .17f) = add(k, x, y + t, half, t)
    /** Due pilastri e un tetto; torna la quota del tetto. */
    private fun hut(x: Float, y: Float, w: Float = 1f, h: Float = 1.7f, leg: Body.Kind = BISCUIT, top: Body.Kind = CUSHION): Float { post(x - w, y, h, leg); post(x + w, y, h, leg); beam(x, y + h, w + .32f, top); return y + h + .34f }
    private fun isle(x: Float, y: Float, half: Float, t: Float = .35f) = add(ISLE, x, y - t, half, t)
    private fun pad(x: Float, y: Float = 0f) = add(Body.Kind.PAD, x, y + .2f, 1f, .2f)
    private fun mill(x: Float, y: Float, len: Float, turn: Float) = add(Body.Kind.MILL, x, y, len, .16f).also { it.w = turn }
    private fun fan(x: Float, half: Float, top: Float) { fans += Sling.Fan(x, half, top) }
    private fun foe(who: Cast, x: Float, y: Float, r: Float = .48f, boss: Boolean = false): Body {
        val b = Body(Body.Kind.FOE, x, y + r, r, r, true, tint++ % 3); b.who = who; b.boss = boss
        b.hp = if (boss) 15f else when (who) { PUDDING -> 5f; CACTUS -> 3f; CLOCK -> 1.4f; GHOST -> 1f; else -> 2f }
        when (who) { PUDDING -> b.weigh(1.5f); SHROOM -> b.bounce = .85f; SNAIL -> b.shell = 1; GHOST -> b.held = true; else -> {} }
        if (boss) b.weigh(1.3f); b.homeY = b.y; out += b; return b
    }
    /** Zattera appesa a un palloncino: scoppiato quello, scende con tutto ciò che porta. Torna la quota del piano. */
    private fun raft(x: Float, y: Float, half: Float, up: Float = 2.2f): Float { val b = Body(Body.Kind.BALLOON, x, y + up, .55f, .55f, true, tint++ % 5).also { it.held = true; out += it }; beam(x, y, half, BISCUIT).also { it.held = true; it.rope = b }; return y + .34f }

    companion object {
        const val COUNT = 24; const val WORLD = 6
        fun plan(level: Int) = plans[(level - 1).coerceIn(plans.indices)]
        private val plans = listOf(
            // ---- 1. Il prato: cuscini, gelatine e i primi imbronciati ----
            Plan("PPP", 1) { pile(14f, 0f, 3); foe(FLUFF, 14f, 3f); foe(FLUFF, 15.4f, 0f) },
            Plan("PPP", 1) { val t = hut(14.5f, 0f); foe(FLUFF, 14.5f, 0f); foe(FLUFF, 13.9f, t); foe(FLUFF, 15.1f, t) },
            Plan("PTP", 1, floatArrayOf(9.5f, 6.2f)) { for (i in 0..2) { pile(13f + i * 2.4f, 0f, i + 1, if (i == 1) JELLY else CUSHION); foe(if (i == 1) SHROOM else FLUFF, 13f + i * 2.4f, i + 1f) } },
            Plan("TPP", 2) { val t = hut(13.2f, 0f, .9f, 1.5f); foe(SHROOM, 13.2f, 0f); foe(FLUFF, 13.2f, t); pile(17f, 0f, 4, JELLY); foe(FLUFF, 17f, 4f); foe(FLUFF, 19f, 0f) },
            Plan("PTPP", 2, floatArrayOf(12f, 7f)) { val t = hut(15.5f, 0f, 1.5f, 1.6f); foe(FLUFF, 15f, 0f); foe(SHROOM, 16f, 0f); val u = hut(15.5f, t, 1f, 1.5f, CUSHION); foe(FLUFF, 15.5f, t); foe(FLUFF, 15.5f, u); box(18.6f, 0f, JELLY); foe(FLUFF, 18.6f, 1f) },
            Plan("PPTP", 2, floatArrayOf(10f, 7.5f)) { pile(13f, 0f, 3); pile(19f, 0f, 3); foe(FLUFF, 13f, 3f); foe(FLUFF, 19f, 3f); beam(16f, 0f, 1.7f, CUSHION, .4f); foe(SHROOM, 16f, .8f, 1.05f, true) },
            // ---- 2. La pasticceria: biscotti fragili, caramello, cioccolato ----
            Plan("DDPB", 2) { for (i in 0..2) { val t = hut(12.8f + i * 2.9f, 0f, .85f, 1.7f, CANDY, BISCUIT); foe(if (i == 1) PUDDING else FLUFF, 12.8f + i * 2.9f, 0f); if (i != 1) box(12.8f + i * 2.9f, t, BISCUIT, .35f) } },
            Plan("DPDB", 2, floatArrayOf(10.5f, 5.6f)) { pile(13.4f, 0f, 4, BISCUIT, .42f); val t = hut(16f, 0f, 1.1f, 1.9f, BISCUIT, CHOCO); foe(SNAIL, 16f, 0f); foe(PUDDING, 16f, t); foe(FLUFF, 13.4f, 3.36f) },
            Plan("BDP", 1) { val t = hut(15f, 0f, 1.6f, 1.5f, CHOCO, CHOCO); foe(FLUFF, 14.4f, 0f); foe(FLUFF, 15.6f, 0f); val u = hut(15f, t, 1.1f, 1.5f, BISCUIT, BISCUIT); foe(SNAIL, 15f, t); foe(FLUFF, 15f, u) },
            Plan("DBTP", 2, floatArrayOf(13.8f, 7.4f)) { for (i in 0..1) { val x = 13f + i * 4.6f; val t = hut(x, 0f, 1f, 1.6f, BISCUIT, CANDY); foe(if (i == 0) FLUFF else SNAIL, x, 0f); val u = hut(x, t, .8f, 1.4f, CANDY, BISCUIT); foe(FLUFF, x, t); if (i == 1) foe(PUDDING, x, u) }; box(15.3f, 0f, CHOCO); foe(SHROOM, 15.3f, 1f) },
            Plan("DTBP", 2) { for (i in 0..3) post(12.6f + i * 2f, 0f, 2.1f, if (i % 2 == 0) CANDY else BISCUIT); for (i in 0..2) { beam(13.6f + i * 2f, 2.1f, .98f, BISCUIT); foe(FLUFF, 13.6f + i * 2f, 2.44f) }; foe(PUDDING, 13.6f, 0f); foe(SNAIL, 17.6f, 0f) },
            Plan("BDDP", 2, floatArrayOf(11f, 8f)) { pile(13.2f, 0f, 2, CHOCO); foe(SNAIL, 13.2f, 2f); val t = hut(16.6f, 0f, 1.5f, 2.4f, BISCUIT, CHOCO); foe(PUDDING, 16.6f, 0f, 1.1f, true); foe(FLUFF, 16f, t); foe(FLUFF, 17.2f, t); pile(20f, 0f, 3, CANDY); foe(FLUFF, 20f, 3f) },
            // ---- 3. Il luna park: popcorn, trampolini, pale che girano ----
            Plan("SPD", 1) { box(15f, 0f, CORN); val t = hut(15f, 0f, 1.7f, 1.9f, BISCUIT, BISCUIT); foe(CLOCK, 14f, t); foe(FLUFF, 16f, t); foe(FLUFF, 14f, 0f); foe(CACTUS, 16.05f, 0f, .45f) },
            Plan("PSD", 1, floatArrayOf(12.6f, 7f)) { pad(12.8f); pile(15.4f, 0f, 4, CUSHION); foe(CACTUS, 15.4f, 4f); val t = hut(18f, 0f, 1f, 1.7f); foe(CLOCK, 18f, 0f); foe(FLUFF, 18f, t) },
            Plan("BSP", 1) { for (i in 0..2) { box(13f + i * 2.5f, 0f, CORN, .45f); box(13f + i * 2.5f, .9f, if (i == 1) JELLY else CUSHION, .45f); foe(if (i == 1) CACTUS else FLUFF, 13f + i * 2.5f, 1.8f) }; pile(20f, 0f, 2, CHOCO); foe(CLOCK, 20f, 2f) },
            Plan("DSPT", 2, floatArrayOf(14f, 7.6f)) { mill(13.2f, 3.2f, 1.7f, 1.6f); val t = hut(17f, 0f, 1.4f, 1.8f, BISCUIT, CHOCO); foe(FLUFF, 16.4f, 0f); box(17.5f, 0f, CORN, .4f); foe(CLOCK, 17f, t); foe(PUDDING, 13.2f, 0f); foe(CACTUS, 20f, 0f) },
            Plan("SBDP", 2) { val t = hut(14f, 0f, 1.1f, 1.6f, CHOCO, CUSHION); foe(CACTUS, 14f, 0f); val u = hut(14f, t, .9f, 1.4f, BISCUIT, BISCUIT); box(14f, t, CORN, .42f); foe(CLOCK, 14f, u); val v = hut(18.4f, 0f, 1.1f, 2.2f, BISCUIT, JELLY); foe(SNAIL, 18.4f, 0f); foe(FLUFF, 17.9f, v); foe(FLUFF, 19f, v) },
            Plan("SBDDP", 3, floatArrayOf(16f, 8.4f)) { pad(12f); mill(13.6f, 4.2f, 1.4f, -1.8f); val t = hut(17f, 0f, 1.8f, 2.6f, CHOCO, CHOCO); foe(CLOCK, 17f, 0f, 1.15f, true); foe(CACTUS, 16f, t); box(17f, t, CORN, .42f); foe(CACTUS, 18f, t); foe(FLUFF, 14f, 0f); foe(FLUFF, 20.4f, 0f) },
            // ---- 4. I castelli in aria: palloncini, isole, vento, fantasmini ----
            Plan("MPSB", 3) { isle(14.4f, 2.4f, 1.9f); foe(ONION, 13.6f, 2.4f); foe(FLUFF, 14.9f, 2.4f); foe(GHOST, 17.6f, 3.6f); val t = raft(19.4f, 2.2f, .9f); foe(FLUFF, 19.4f, t) },
            Plan("PDMBS", 3) { val t = raft(14f, 3.2f, 1.5f); foe(FLUFF, 13.3f, t); foe(ONION, 14.7f, t); box(14f, 0f); foe(PUDDING, 14f, 1f); fan(17.2f, .8f, 6f); isle(20f, 3.6f, 1.3f); foe(CLOUD, 20f, 3.6f); foe(GHOST, 17.2f, 6.2f) },
            Plan("TMSPB", 3, floatArrayOf(17f, 7.6f)) { val a = raft(13.4f, 1.6f, .95f); val b = raft(18.4f, 3f, .95f); foe(SNAIL, 13.4f, a); foe(ONION, 18.4f, b); isle(16f, 1.7f, .9f); val t = hut(16f, 1.7f, .6f, 1.2f, CANDY, BISCUIT); foe(GHOST, 16f, 4.8f); foe(FLUFF, 16f, t); foe(CACTUS, 20.6f, 0f) },
            Plan("MBDSP", 3) { fan(12.4f, .8f, 5.5f); isle(15.4f, 3.4f, 1.6f); val t = hut(15.4f, 3.4f, 1f, 1.4f, BISCUIT, CANDY); foe(ONION, 15.4f, 3.4f); foe(CLOUD, 15.4f, t); foe(FLUFF, 14.6f, 0f); foe(CLOCK, 16.2f, 0f); pile(19.6f, 0f, 3, JELLY); foe(GHOST, 19.6f, 4.2f); foe(SNAIL, 19.6f, 3f) },
            Plan("SDBMP", 3, floatArrayOf(12.6f, 8f)) { isle(13.6f, 1.6f, 1.2f); val t = hut(13.6f, 1.6f, .8f, 1.3f, CHOCO, CHOCO); foe(PUDDING, 13.6f, 1.6f); foe(CACTUS, 13.6f, t); mill(17f, 3.4f, 1.5f, 1.7f); val r = raft(20.2f, 3.4f, 1f); foe(CLOCK, 20.2f, r); foe(ONION, 17f, 0f); box(18.6f, 0f, CORN); foe(GHOST, 17f, 5.9f) },
            Plan("BSDMPBD", 6, floatArrayOf(11f, 8.4f)) { val a = hut(13f, 0f, .9f, 2f, BISCUIT, CHOCO); foe(SNAIL, 13f, 0f); foe(CLOCK, 13f, a); isle(17f, 2.6f, 2.1f); box(15.4f, 2.6f, CORN, .42f); foe(CLOUD, 17.1f, 2.6f, 1.2f, true).hp = 7f; foe(GHOST, 14.6f, 6.4f); foe(GHOST, 19.4f, 6.4f); val t = raft(20.8f, 1.8f, .8f); foe(ONION, 20.8f, t); foe(PUDDING, 17f, 0f) })
    }
}
