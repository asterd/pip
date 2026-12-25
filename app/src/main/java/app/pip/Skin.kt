package app.pip

import android.content.Context

/** Aspetti di Pip. Le espressioni e i movimenti sono gli stessi per tutti. */
enum class Skin(val title: Int, val top: Int, val bottom: Int, val paw: Int) {
    CUB(R.string.skin_cub, 0xFFFFA574.toInt(), 0xFFFF7A48.toInt(), 0xFFFF8A5A.toInt()),
    BOT(R.string.skin_bot, 0xFFFFFFFF.toInt(), 0xFFC3CEDD.toInt(), 0xFFDCE4EE.toInt()),
    FLUFF(R.string.skin_fluff, 0xFFD9CBFF.toInt(), 0xFFA68BEB.toInt(), 0xFFBDA6F5.toInt()),
    MONKEY(R.string.skin_monkey, 0xFFA9714B.toInt(), 0xFF7A4A2E.toInt(), 0xFF9A6441.toInt());

    fun next() = entries[(ordinal + 1) % entries.size]

    companion object {
        fun current(c: Context): Skin {
            val n = c.getSharedPreferences("pip", Context.MODE_PRIVATE).getString("skin", null)
            return entries.firstOrNull { it.name == n } ?: CUB
        }
        fun choose(c: Context, s: Skin) = c.getSharedPreferences("pip", Context.MODE_PRIVATE).edit().putString("skin", s.name).apply()
    }
}
