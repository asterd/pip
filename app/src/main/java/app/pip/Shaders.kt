package app.pip

/** Il disegno delle scene, nel linguaggio della scheda grafica (AGSL). In ogni scena l'altezza dello schermo vale 1, con lo zero in alto. */
internal object Shaders {
    private const val BASE = """
uniform float2 r; uniform float t; uniform float hour; uniform float3 tap;
float hash(float2 p) { float3 q = fract(float3(p.xyx) * .1031); q += dot(q, q.yzx + 33.33); return fract((q.x + q.y) * q.z); }
float noise(float2 p) { float2 i = floor(p); float2 f = fract(p); f = f * f * (3. - 2. * f);
    return mix(mix(hash(i), hash(i + float2(1, 0)), f.x), mix(hash(i + float2(0, 1)), hash(i + float2(1, 1)), f.x), f.y); }
float fbm(float2 p) { float v = 0.; float a = .5; for (int i = 0; i < 4; i++) { v += a * noise(p); p = float2(p.x * 1.6 + p.y * 1.2, p.y * 1.6 - p.x * 1.2) + 7.3; a *= .5; } return v; }
float stars(float2 p, float n, float keep) { float2 g = p * n; float2 i = floor(g); float h = hash(i); if (h < keep) return 0.;
    float2 c = float2(hash(i + 3.7), hash(i + 9.1)) * .7 + .15; float d = length(fract(g) - c); float b = hash(i + 5.3);
    return smoothstep(.05 + .13 * b * b, 0., d) * (.45 + .55 * b) * (.75 + .25 * sin(t * (1. + 2. * b) + h * 90.)); }
float3 scene(float2 p, float w);
half4 main(float2 xy) {
    float2 p = xy / r.y; float w = r.x / r.y; float2 d = p - tap.xy * float2(w, 1.); float l = length(d);
    float ring = exp(-pow((l - tap.z * .42) * 16., 2.)) * exp(-tap.z * 2.2) * step(tap.z, 4.);
    p -= d / max(l, .001) * ring * .035; 
    float3 c = scene(p, w) + ring * float3(.10, .11, .13);
    c += (hash(xy + fract(t) * 60.) - .5) * .014;
    return half4(half3(clamp(c, 0., 1.)), 1.);
}
"""
    fun of(s: Scene) = BASE + when (s) { Scene.AURORA -> AURORA; Scene.GALAXY -> GALAXY; Scene.HILLS -> HILLS; Scene.DEEP -> DEEP; Scene.RAIN -> RAIN; Scene.SEA -> SEA; Scene.SNOW -> SNOW; Scene.PETALS -> PETALS; Scene.CLOUDS -> CLOUDS; Scene.LAVA -> LAVA; Scene.NEON -> NEON; Scene.WOODS -> WOODS; Scene.PAPER -> PAPER; else -> SILK }

    /** Tende di luce sopra i monti, riflesse nel lago. */
    private const val AURORA = """
float curtain(float2 p, float base, float k) {
    float s = p.x * 3.2 + k * 5.; float wave = sin(s * 1.25 + t * .16) * .060 + sin(s * 2.9 - t * .11 + k) * .030 + (noise(float2(s * 1.4, t * .09 + k)) - .5) * .10;
    float d = base + wave - p.y; float u = p.x + wave * 1.6; float ray = .30 + 1.5 * pow(noise(float2(u * 62. + k * 9., t * .30 + p.y * .8)), 1.6) * (.35 + noise(float2(u * 17. - t * .10, k * 3.))) + .35 * noise(float2(u * 8. + t * .07, k));
    return smoothstep(-.018, .02, d) * (exp(-max(d, 0.) * 5.) * .75 + exp(-max(d, 0.) * 26.) * .55) * ray * (.55 + .7 * noise(float2(p.x * 3. + t * .07, k * 7. + t * .05)));
}
float3 scene(float2 p, float w) {
    float lake = .795; float mirror = step(lake, p.y); float2 q = p;
    if (mirror > .5) { float z = p.y - lake; q.y = lake - z * 2.1; q.x += (noise(float2(p.x * 9., z * 90. / (.12 + z) - t * .5)) - .5) * (.010 + z * .16); }
    float3 c = mix(float3(.018, .03, .10), float3(.05, .16, .24), smoothstep(0., .75, q.y));
    c += stars(q, 46., .80) * float3(.85, .92, 1.) + stars(q + 4., 90., .86) * .5;
    float a = curtain(q, .61, 0.); float b = curtain(q, .47, 1.); float e = curtain(q, .34, 2.);
    c += a * mix(float3(.15, 1., .62), float3(.12, .55, .95), smoothstep(.0, .24, .61 - q.y));
    c += b * mix(float3(.10, .85, .70), float3(.55, .30, .95), smoothstep(.0, .24, .47 - q.y)) * .85;
    c += e * mix(float3(.45, .45, 1.), float3(.95, .30, .70), smoothstep(.0, .25, .34 - q.y)) * .6;
    float far = .70 - .10 * fbm(float2(q.x * 5. + 3., 1.)) + .03; float near = .765 - .12 * fbm(float2(q.x * 7. + 11., 5.)) + .035;
    float glow = (a + b) * .12; c = mix(c, float3(.045, .105, .165) + glow, smoothstep(-.002, .003, q.y - far)); c = mix(c, float3(.016, .042, .075) + glow * .3, smoothstep(-.002, .002, q.y - near));
    if (mirror > .5) { float z = p.y - lake; c = c * (.86 - z * 1.1) + float3(.01, .03, .05); c += exp(-z * 260.) * float3(.10, .22, .22); }
    return c;
}
"""

    /** Una spirale che gira piano, vista di sbieco. */
    private const val GALAXY = """
float3 scene(float2 p, float w) {
    float2 q = p - float2(w * .52, .36); float2 e = float2(q.x * .82 + q.y * .57, q.y * .82 - q.x * .57); e.y *= 1.9;
    float d = length(e); float a = atan(e.y, e.x); float warp = fbm(e * 7. + 3.);
    float turn = a + log(d + .02) * 2.7 - t * .035; float arm = pow(.5 + .5 * cos(2. * turn + (warp - .5) * 2.6), 1.7);
    float2 s = float2(cos(turn), sin(turn)) * d; float dust = fbm(s * 15. + 20.); float disk = exp(-d * 5.2);
    float3 c = mix(float3(.025, .018, .075), float3(.075, .025, .12), fbm(p * 2.6 + float2(t * .006, 3.)));
    float neb = fbm(p * 3.4 + float2(9., t * .012)); c += pow(neb, 3.) * float3(.35, .12, .55) * .9 + pow(fbm(p * 3. + 31.), 3.5) * float3(.05, .30, .60);
    c += stars(p, 40., .74) * float3(.80, .88, 1.) + stars(p + 7., 80., .78) * float3(1., .85, .75) * .6 + stars(p + 2., 17., .90) * float3(1., .93, .85);
    float3 tint = mix(float3(1., .66, .42), mix(float3(.86, .36, .78), float3(.28, .48, 1.), smoothstep(.12, .42, d)), smoothstep(.02, .16, d));
    c += tint * arm * disk * (.35 + 1.5 * dust) * 1.35; c += stars(s * 1.3 + 5., 120., .55) * arm * disk * 1.6;
    c -= smoothstep(.50, .72, dust) * arm * disk * float3(.26, .32, .34); c += float3(1., .80, .56) * (exp(-d * 24.) * 1.1 + exp(-d * 9.) * .34);
    return 1. - exp(-max(c, 0.) * 1.45);
}
"""

    /** Colline che seguono l'ora vera: alba, giorno, tramonto, notte. */
    private const val HILLS = """
float3 scene(float2 p, float w) {
    float g = (hour - 6.3) / 12.4 * 3.14159; float h = sin(g); float day = smoothstep(-.05, .42, h); float dusk = exp(-h * h * 11.); float night = 1. - smoothstep(-.32, .02, h);
    float3 hi = mix(float3(.03, .045, .14), mix(float3(.25, .30, .56), float3(.25, .53, .86), day), 1. - night);
    float3 lo = mix(float3(.10, .15, .31), mix(float3(1., .62, .42), float3(.74, .89, .97), day), 1. - night);
    float y = smoothstep(.0, .62, p.y); float3 c = mix(hi, lo, y * y * .9 + y * .1); c += dusk * float3(.42, .10, .16) * smoothstep(.12, .42, p.y) * smoothstep(.62, .34, p.y) * .6;
    c += stars(p, 44., .80) * night * smoothstep(.55, .2, p.y) + stars(p + 5., 85., .84) * .5 * night * smoothstep(.55, .2, p.y);
    float path = fract((hour - 6.3) / 24.8) * 2.; float2 sun = float2(w * (.12 + .76 * path), .54 - .36 * sin(clamp(path, 0., 1.) * 3.14159)); float ds = length(p - sun);
    float up = step(path, 1.); float3 warm = mix(float3(1., .58, .34), float3(1., .95, .80), day);
    c += warm * up * (exp(-ds * 6.5) * .42 + exp(-ds * 22.) * .3); c = mix(c, mix(float3(1., .80, .58), float3(1., .98, .90), day), up * smoothstep(.043, .039, ds));
    float mp = path - 1.; float2 moon = float2(w * (.12 + .76 * mp), .44 - .25 * sin(clamp(mp, 0., 1.) * 3.14159)); float dm = length(p - moon); float bite = smoothstep(.030, .034, length(p - moon - float2(.017, -.009)));
    c += (1. - up) * float3(.45, .55, .85) * exp(-dm * 9.) * .35; c = mix(c, float3(.96, .95, .86), (1. - up) * smoothstep(.036, .033, dm) * bite);
    float cl = fbm(float2(p.x * 3.2 - t * .012, p.y * 11.)); float puff = smoothstep(.50, .74, cl) * smoothstep(.04, .16, p.y) * smoothstep(.52, .36, p.y);
    c = mix(c, mix(lo, float3(1.), .55 * day + .12), puff * mix(.28, .72, day + dusk * .3));
    float3 fog = mix(c, lo, .5); float3 base = mix(float3(.035, .085, .135), mix(float3(.33, .22, .30), float3(.20, .50, .40), day), 1. - night);
    for (int i = 0; i < 5; i++) { float k = float(i); float z = k / 4.; float f = 2.2 + k * .5;
        float line = .50 + k * .088 - (.10 - k * .008) * (fbm(float2(p.x * f + k * 13.7, k * 3.1)) - .28) - .018 * sin(p.x * (5. + k) + k * 2.);
        float in1 = p.y - line; float3 col = mix(mix(lo, base, .30), base * (1.15 - z * .55), z); col += warm * up * exp(-length(float2(p.x - sun.x, line - sun.y)) * 5.) * exp(-max(in1, 0.) * 34.) * .30;
        float mist = fbm(float2(p.x * 4. + t * .02 * (1. + k), p.y * 9. + k)); col = mix(col, lo, smoothstep(.02, .16, in1) * (1. - z) * .42 * (.4 + mist));
        float tree = line; for (int j = 0; j < 2; j++) { float x = p.x * (118. - k * 17.) + k * 5. + float(j) * 37.5; float id = floor(x); float tall = (.008 + .021 * hash(float2(id, k + float(j) * 9.))) * (.45 + .85 * z) * smoothstep(.40, .62, noise(float2(id * .13, k * 9.)));
            float up1 = (line + .002 - p.y) / max(tall, .0004); float half1 = (1. - up1) * .55 * (.62 + .38 * fract(-up1 * 3.4 + .1)); if (abs(fract(x) - .5) < half1 && up1 > 0. && up1 < 1.) tree = min(tree, p.y - .002); }
        c = mix(c, col, smoothstep(-.0012, .0018, p.y - min(line, k > 1.5 ? tree : line))); }
    float2 fl = p * float2(9., 9.) + float2(sin(t * .3 + p.y * 5.) * .3, t * .05); float2 fi = floor(fl); float on = step(.80, hash(fi)) * smoothstep(.70, .80, p.y);
    c += on * night * exp(-length(fract(fl) - .5 - .2 * float2(sin(t + hash(fi) * 9.), cos(t * .7 + hash(fi) * 5.))) * 13.) * (.5 + .5 * sin(t * 1.7 + hash(fi) * 40.)) * float3(1., .88, .42) * 1.4;
    return c;
}
"""

    /** Sott'acqua: raggi dall'alto, bollicine e meduse luminose. */
    private const val DEEP = """
float3 jelly(float2 p, float2 o, float s, float k, float3 tint) {
    float beat = sin(t * 1.3 + k * 2.); float2 q = (p - o - float2(sin(t * .17 + k) * .05, sin(t * .23 + k * 3.) * .035 - beat * .004)) / s; q.x /= 1. - beat * .07;
    float3 c = float3(0.); float d = length(q * float2(1., q.y < 0. ? 1. : 2.6)); float edge = .32 + .018 * sin(q.x * 26. + k) * smoothstep(-.05, .1, q.y);
    float bell = smoothstep(edge, edge - .03, d); c += tint * bell * (.16 + .75 * smoothstep(.10, .32, d) * smoothstep(.2, -.3, q.y) + .30 * smoothstep(.06, -.1, abs(q.x) - .1)); c += tint * exp(-max(d - .30, 0.) * 7.) * .17;
    c += bell * exp(-length(q - float2(-.10, -.17)) * 13.) * .55;
    if (q.y > 0. && q.y < 1.6) for (int i = 0; i < 6; i++) { float n = float(i); float x = (n - 2.5) * .092 + sin(q.y * (5. + n * .4) - t * 1.5 + n * 1.7 + k) * .045 * q.y; float len = .75 + .75 * hash(float2(n, k));
        c += tint * smoothstep(.016 + .012 * q.y, .0, abs(q.x - x)) * smoothstep(len, len * .2, q.y) * .50 * smoothstep(.0, .08, q.y); }
    return c;
}
float3 scene(float2 p, float w) {
    float3 c = mix(float3(.10, .52, .64), float3(.02, .17, .36), smoothstep(-.1, .48, p.y)); c = mix(c, float3(.008, .035, .11), smoothstep(.38, 1., p.y));
    float2 v = p - float2(w * .72, -.32); float a = v.x / v.y; float ray = noise(float2(a * 13. + t * .06, t * .11)) * .6 + noise(float2(a * 29. - t * .09, 4. + t * .14)) * .4;
    c += pow(ray, 2.2) * float3(.45, .85, .80) * smoothstep(.86, -.05, p.y) * .62; float cau = 1. - abs(noise(p * float2(12., 30.) + float2(t * .3, t * .2)) - noise(p * float2(14., 26.) - float2(t * .25, 3.))) * 5.; c += max(cau, 0.) * float3(.3, .55, .5) * smoothstep(.16, -.02, p.y) * .5;
    for (int i = 0; i < 3; i++) { float n = float(i); float s = 9. + n * 6.; float2 g = p * s + float2(sin(p.y * 5. + t * .5 + n) * .25, t * (.55 - n * .09)); float2 id = floor(g); float h = hash(id + n * 17.);
        if (h > .82) { float2 o = .28 + .44 * float2(hash(id + 2.), hash(id + 5.)); float rad = .05 + .13 * hash(id + 8.); float d = length(fract(g) - o); c += (smoothstep(rad, rad - .03, d) * smoothstep(rad * .35, rad, d) * .30 + smoothstep(.05, .0, length(fract(g) - o + rad * .4)) * .55) * float3(.7, .95, 1.) * (1. - n * .22); } }
    c += jelly(p, float2(w * .27, .27), .235, 1., float3(1., .58, .70)); c += jelly(p, float2(w * .78, .46), .15, 2.6, float3(.62, .66, 1.)) * .8; c += jelly(p, float2(w * .42, .70), .10, 4.1, float3(.45, .92, .92)) * .55;
    c += stars(p * float2(1., 1.) + float2(sin(t * .1) * .02, -t * .006), 38., .80) * float3(.5, .8, .85) * .30;
    float sand = p.y - .965 + .03 * fbm(float2(p.x * 6., 2.)); c = mix(c, float3(.012, .045, .10), smoothstep(-.004, .012, sand));
    for (int i = 0; i < 9; i++) { float n = float(i); float hgt = .06 + .13 * hash(float2(n, 7.)); float x0 = w * (n + .2 + .6 * hash(float2(n, 3.))) / 9.; float z = (.99 - p.y) / hgt; if (z > 0. && z < 1.) { float x = x0 + sin(z * 3. + t * .6 + n) * .012 * z; c = mix(c, float3(.012, .075, .11), smoothstep(.0072 * (1. - z), .0, abs(p.x - x) - .004 * (1. - z)) * .9); } }
    return c;
}
"""

    /** Seta che scorre, con i colori di Pip. */
    private const val SILK = """
float3 scene(float2 p, float w) {
    float s = t * .05; float2 q = float2(p.x * .86 - p.y * .50, p.x * .50 + p.y * .86) * 2.1; q += float2(fbm(q * .55 + s) - .5, fbm(q * .55 + 9. - s) - .5) * 1.5;
    float f0 = 0.; float f1 = 0.; float hue = 0.;
    for (int k = 0; k < 2; k++) { float2 v = q + (k == 1 ? float2(.012, .010) : float2(0.)); float2 b = v; b += .55 * float2(sin(v.y * 1.7 + s * 2.), cos(v.x * 1.9 - s * 1.6)); b += .24 * float2(sin(b.y * 3.9 - s * 3.), cos(b.x * 3.5 + s * 2.4)); b += .10 * float2(sin(b.y * 8.3 + s * 3.), cos(b.x * 7.7 - s * 3.));
        float f = sin(b.y * 5.2 + b.x * 1.3) * .5 + sin(b.y * 9.7 - b.x * 2.1 + s * 2.) * .20; if (k == 0) { f0 = f; hue = b.x * .9 + b.y * .75; } else f1 = f; }
    float slope = (f1 - f0) * 9.; float k = .5 + .5 * sin(hue * 2.1 + s * 2. + p.y * 1.6);
    float3 c = mix(float3(.44, .20, .60), float3(.93, .33, .50), smoothstep(.0, .5, k)); c = mix(c, float3(1., .56, .38), smoothstep(.42, .82, k)); c = mix(c, float3(1., .78, .58), smoothstep(.80, 1.05, k));
    float lit = .5 + .5 * slope / sqrt(1. + slope * slope); c = mix(c, float3(.42, .13, .50), pow(1. - lit, 1.6) * .85); c = mix(c, float3(1., .90, .80), pow(lit, 5.) * .55); c *= 1.04 + .05 * f0;
    return c;
}
"""

    /** Luci della città dietro un vetro bagnato. */
    private const val RAIN = """
float3 city(float2 p, float w) {
    float3 c = mix(float3(.045, .06, .135), float3(.20, .11, .20), smoothstep(.1, .66, p.y)); c = mix(c, float3(.05, .04, .09), smoothstep(.66, 1., p.y));
    for (int i = 0; i < 3; i++) { float n = float(i); float s = 5.2 + n * 3.4; float2 g = float2(p.x * s + n * 3.3, p.y * s + n * 1.7); float2 id = floor(g); float2 f = fract(g);
        float h = hash(id + n * 31.); float y = (id.y + .5 - n * 1.7) / s; float keep = smoothstep(.16, .52, y) * smoothstep(1.02, .74, y);
        if (h < keep * .74) { float2 o = .36 + .28 * float2(hash(id + 1.), hash(id + 2.)); float rad = .20 + .14 * hash(id + 6.); float d = length(f - o); float disk = smoothstep(rad, rad - .07, d) * (.62 + .5 * smoothstep(rad * .5, rad, d)); float k = hash(id + 11.);
            float3 col = k < .42 ? float3(1., .62, .26) : k < .62 ? float3(1., .30, .30) : k < .80 ? float3(1., .86, .62) : k < .92 ? float3(.30, .72, .95) : float3(.85, .42, .95);
            c += col * disk * (.30 + .42 * hash(id + 4.)) * (.86 + .14 * sin(t * (.4 + k) + h * 60.)); } }
    return c;
}
float3 drops(float2 p) {
    float2 n = float2(0.); float wet = 0.;
    for (int i = 0; i < 2; i++) { float s = 13. + float(i) * 15.; float2 g = p * s + float(i) * 9.; float2 id = floor(g); float h = hash(id + 41.); float life = fract(t * (.03 + .03 * h) + h * 7.); float2 d = fract(g) - .3 - .4 * float2(hash(id + 13.), hash(id + 17.)); float rad = (.10 + .17 * h) * smoothstep(1., .86, life) * smoothstep(.0, .06, life) * step(.42, hash(id + 23.)); float m = rad > .02 ? smoothstep(rad, rad * .72, length(d)) : 0.; n += d * m * 1.5; wet = max(wet, m); }
    float2 g = p * float2(9., 1.9); float col = floor(g.x); float sp = .13 + .16 * hash(float2(col, 3.)); g.y -= t * sp + hash(float2(col, 1.)) * 9.; float2 id = floor(g); float h = hash(id + 77.);
    if (h > .52) { float2 f = fract(g); float wob = .5 + .22 * sin(p.y * 17. + h * 30.) * .8; float yy = .78 + .06 * sin(t * 1.4 + h * 20.); float2 d = float2((f.x - wob) / 9., (f.y - yy) / 1.9); d.y *= d.y < 0. ? .72 : 1.; float m = smoothstep(.0155, .0115, length(d)); n += d * 9. * m * 1.5; wet = max(wet, m);
        float trail = smoothstep(.0065, .0035, abs(d.x)) * smoothstep(.0, .5, f.y) * step(f.y, yy); n.x += d.x * trail * 26.; wet = max(wet, trail * .65); }
    return float3(n, wet);
}
float3 scene(float2 p, float w) {
    float3 d = drops(p); float2 q = p - d.xy * .52; float3 c = city(q, w); float3 haze = mix(float3(.11, .10, .18), float3(.30, .19, .24), smoothstep(.1, .7, p.y));
    c = mix(mix(c, haze, .20), c * 1.32 + .012, d.z); float2 l = d.xy; c += pow(clamp(dot(l, float2(-.75, -.95)) * 3.2, 0., 1.), 3.) * d.z * .55; c -= smoothstep(.10, .30, l.y) * d.z * .10;
    return c;
}
"""

    /** Il sole che tocca il mare, con la scia sulle onde. */
    private const val SEA = """
float3 sky(float2 p, float2 sun) {
    float y = clamp(p.y / .52, 0., 1.); float3 c = mix(float3(.20, .16, .42), float3(.78, .32, .48), smoothstep(.0, .62, y)); c = mix(c, float3(1., .62, .36), smoothstep(.50, .98, y)); float d = length(p - sun);
    float cl = fbm(float2(p.x * 2.4 + t * .008, p.y * 15.)); float k = smoothstep(.46, .72, cl) * smoothstep(.03, .14, p.y) * smoothstep(.52, .40, p.y); c = mix(c, mix(float3(.42, .22, .46), float3(1., .66, .50), smoothstep(.1, .45, p.y)), k * .75);
    c += float3(1., .55, .30) * exp(-d * 5.) * .40; return mix(c, float3(1., .93, .74), smoothstep(.084, .080, d));
}
float3 scene(float2 p, float w) {
    float2 sun = float2(w * .5, .47); float h = .52; if (p.y < h) { float3 c = sky(p, sun);
        float isl = h - .040 * smoothstep(.30, .0, abs(p.x - w * .98)) * (.6 + .8 * fbm(float2(p.x * 22., 3.))) - .022 * smoothstep(.16, .0, abs(p.x + .02)) * (.6 + .8 * fbm(float2(p.x * 30., 9.))); return mix(c, float3(.26, .12, .28), smoothstep(-.001, .001, p.y - isl) * step(isl, h - .001)); }
    float z = (p.y - h) / (1. - h); float dep = 1. / (z + .045); float2 q = float2((p.x - w * .5) * dep * 1.5, dep * 2.6); float a = noise(float2(q.x * 1.3 + t * .18, q.y * 5. + t * .75)); float b = noise(float2(q.x * 3.1 - t * .25, q.y * 11. + t * 1.1)); float wave = a * .62 + b * .38;
    float2 m = float2(p.x + (wave - .5) * .10 * (.25 + z), h - (p.y - h) * .85 - (wave - .5) * .14 * (.15 + z)); float3 c = sky(clamp(m, float2(-1., .02), float2(2., .515)), float2(w * .5, -9.)) * mix(.74, .36, z); c = mix(c, float3(.10, .10, .28), z * .55);
    float path = exp(-pow((p.x - w * .5) / (.050 + z * .15), 2.)); c += float3(1., .66, .38) * path * smoothstep(.50 + z * .10, .74, wave) * (1.15 - z * .55); c += float3(1., .60, .42) * path * .20 * (1. - z); c += float3(1., .72, .58) * smoothstep(.70, .90, wave) * .16 * (1. - z * .5);
    return c;
}
"""

    /** Notte d'inverno: luna, abeti e neve a larghe falde. */
    private const val SNOW = """
float fir(float2 p, float x, float base, float s) { float u = (base - p.y) / s; if (u < 0. || u > 1.) return 0.; float half1 = (1. - u) * .24 * (.60 + .55 * fract(-u * 5. + .05)); return smoothstep(half1, half1 - .02, abs(p.x - x) / s); }
float3 scene(float2 p, float w) {
    float3 c = mix(float3(.045, .075, .20), float3(.22, .33, .55), smoothstep(.0, .66, p.y)); c += stars(p, 42., .80) * smoothstep(.5, .1, p.y); float2 mo = float2(w * .70, .19); float d = length(p - mo);
    c += float3(.60, .72, 1.) * (exp(-d * 6.) * .38 + exp(-d * 20.) * .25); float cr = fbm((p - mo) * 30.); c = mix(c, float3(.95, .96, 1.) - .13 * smoothstep(.45, .7, cr), smoothstep(.062, .059, d));
    for (int i = 0; i < 4; i++) { float k = float(i); float z = k / 3.; float base = .60 + k * .092; float line = base - .055 * (noise(float2(p.x * (2.2 + k * .4) + k * 7.1, k)) - .3); float3 far = float3(.27, .37, .58); float3 leaf = mix(far * .84, float3(.035, .075, .15), z); float3 snow = mix(float3(.36, .47, .68), float3(.72, .81, .95), z * z * .75 + .10);
        float s0 = .085 + .055 * k; float n = 11. - k * 2.; for (int j = 0; j < 2; j++) { float x = p.x * n + k * 3.3 + float(j) * .5; float id = floor(x); float h = hash(float2(id, k * 5. + float(j))); if (h > .30) { float cx = (id + .5 + (h - .65) * .5 - k * 3.3 - float(j) * .5) / n; float s = s0 * (.65 + .5 * h); float b1 = base - .055 * (noise(float2(cx * (2.2 + k * .4) + k * 7.1, k)) - .3) + .012;
            float f = fir(p, cx, b1, s); float cap = fract(-(b1 - p.y) / s * 5. + .05); float3 col = mix(leaf, snow, smoothstep(.45, .95, cap) * .60 * smoothstep(.10, -.10, (p.x - cx) / s) + smoothstep(.72, 1., cap) * .25); c = mix(c, col, f); } }
        float g = p.y - line; float3 ground = snow * (.90 + .12 * noise(float2(p.x * 7., p.y * 18. + k))); ground += float3(.12, .14, .18) * exp(-max(g, 0.) * 60.) * z; c = mix(c, ground, smoothstep(-.0015, .0015, g)); c = mix(c, far, smoothstep(.0, .11, g) * (1. - z) * .35); }
    for (int i = 0; i < 4; i++) { float k = float(i); float s = 26. - k * 6.; float2 g = p * s + float2(sin(t * .35 + p.y * 3. + k * 2.) * .45 + t * .10, -t * (.75 + k * .10)); float2 id = floor(g); float h = hash(id + k * 19.); if (h > .52) { float2 o = .28 + .44 * float2(hash(id + 3.), hash(id + 8.)); float r1 = .06 + .11 * hash(id + 5.); c = mix(c, float3(.97, .98, 1.), smoothstep(r1, r1 * (.60 - k * .14), length(fract(g) - o)) * (.88 - k * .13)); } }
    return c;
}
"""

    /** Fiori di ciliegio e petali nel vento. */
    private const val PETALS = """
float bloom(float2 q, float turn) { float a = atan(q.y, q.x) + turn; float e = .62 + .38 * pow(abs(cos(a * 2.5)), .7); return length(q) / e; }
float limb(float2 p, float2 a, float2 b, float r1, float r2) { float2 d = b - a; float u = clamp(dot(p - a, d) / dot(d, d), 0., 1.); return length(p - a - d * u) - mix(r1, r2, u); }
float3 scene(float2 p, float w) {
    float3 c = mix(float3(.63, .74, .93), float3(.99, .84, .86), smoothstep(-.05, .62, p.y)); c = mix(c, float3(1., .93, .84), smoothstep(.5, 1.05, p.y)); c += exp(-length(p - float2(w * .82, .62)) * 3.2) * float3(.16, .12, .06);
    for (int i = 0; i < 3; i++) { float n = float(i); float2 g = p * (3.1 + n * 1.3) + n * 4.7; float2 id = floor(g); float h = hash(id + n * 7.); if (h > .5) { float d = length(fract(g) - .5 - .12 * float2(sin(t * .12 + h * 9.), cos(t * .1 + h * 5.))); c = mix(c, h > .75 ? float3(1.) : float3(1., .72, .80), smoothstep(.34, .22, d) * .16); } }
    float hill = .83 - .07 * fbm(float2(p.x * 3., 4.)); c = mix(c, float3(.90, .74, .82), smoothstep(-.002, .003, p.y - hill) * .8); hill = .90 - .06 * fbm(float2(p.x * 4. + 5., 8.)); c = mix(c, float3(.80, .60, .72), smoothstep(-.002, .003, p.y - hill) * .85);
    float sway = sin(t * .5) * .004; float2 q = p + float2(0., sway * (1. - p.x)); float b = limb(q, float2(w + .03, .02), float2(w * .62, .135), .016, .009); b = min(b, limb(q, float2(w * .62, .135), float2(w * .20, .165), .009, .003)); b = min(b, limb(q, float2(w * .72, .11), float2(w * .55, .27), .007, .002)); b = min(b, limb(q, float2(w * .46, .148), float2(w * .30, .245), .005, .0015)); b = min(b, limb(q, float2(w * .86, .06), float2(w * .90, .25), .007, .002));
    c = mix(c, float3(.36, .22, .26), smoothstep(.0012, -.0012, b));
    for (int i = 0; i < 3; i++) { float n = float(i); float s = 17. + n * 3.; float2 g = q * s + n * 5.3; float2 id = floor(g); float2 o = .5 + .22 * float2(hash(id + n) - .5, hash(id + n + 4.) - .5); float2 at = (id + o - n * 5.3) / s;
        float near = limb(at, float2(w + .03, .02), float2(w * .62, .135), .0, .0); near = min(near, limb(at, float2(w * .62, .135), float2(w * .20, .165), .0, .0)); near = min(near, limb(at, float2(w * .72, .11), float2(w * .55, .27), .0, .0)); near = min(near, limb(at, float2(w * .46, .148), float2(w * .30, .245), .0, .0)); near = min(near, limb(at, float2(w * .86, .06), float2(w * .90, .25), .0, .0));
        if (near < .034 && hash(id + n * 13.) > .30) { float h = hash(id + 21.); float d = bloom(fract(g) - o, h * 6. + sway * 20.); float rad = .36 + .10 * h; float m = smoothstep(rad, rad - .05, d); float3 col = mix(float3(1., .60, .72), float3(1., .90, .93), smoothstep(.02, rad, d) * .85 + .1 * h); col = mix(col, float3(.86, .30, .46), smoothstep(.11, .04, d)); c = mix(c, float3(.72, .42, .54), smoothstep(rad + .09, rad - .02, d) * .28); c = mix(c, col, m); } }
    for (int i = 0; i < 3; i++) { float n = float(i); float s = 8.5 - n * 2.; float2 g = p * s + float2(t * (.16 + n * .05) + sin(p.y * 4. + t * .4 + n) * .3, -t * (.30 + n * .08)); float2 id = floor(g); float h = hash(id + n * 23.); if (h > .62) { float2 v = fract(g) - .5 - .2 * float2(hash(id + 1.) - .5, hash(id + 2.) - .5); float a = t * (.6 + h) + h * 20.; v = float2(v.x * cos(a) + v.y * sin(a), v.y * cos(a) - v.x * sin(a)); v.y /= .35 + .55 * abs(sin(a * .7 + h * 5.)); float d = length(v * float2(1., 1.25)) + .05 * smoothstep(.0, .12, v.x) ; float rad = .085 + .03 * h;
        c = mix(c, mix(float3(1., .66, .76), float3(1., .88, .91), smoothstep(-.1, .1, v.x)), smoothstep(rad, rad - .018 - n * .022, d) * (.95 - n * .15)); } }
    return c;
}
"""

    /** Un mare di nuvole visto dall'alto, all'alba. */
    private const val CLOUDS = """
float3 scene(float2 p, float w) {
    float3 c = mix(float3(.24, .32, .64), float3(.66, .60, .86), smoothstep(.0, .30, p.y)); c = mix(c, float3(1., .77, .70), smoothstep(.22, .52, p.y)); c += stars(p, 44., .84) * smoothstep(.26, .0, p.y) * .8;
    float2 sun = float2(w * .30, .44); float d = length(p - sun); c += float3(1., .74, .48) * exp(-d * 5.) * .42; c = mix(c, float3(1., .96, .86), smoothstep(.052, .048, d));
    float wisp = fbm(float2(p.x * 2. - t * .01, p.y * 13.)); c = mix(c, float3(1., .88, .86), smoothstep(.52, .78, wisp) * .45 * smoothstep(.05, .2, p.y) * smoothstep(.46, .34, p.y));
    for (int i = 0; i < 6; i++) { float k = float(i); float z = k / 5.; float s = 5.6 - k * .62; float x = p.x * s + k * 5.7 + t * (.010 + .012 * k); float line = .47 + .085 * k; float2 id0 = float2(floor(x), k); float top = 9.;
        for (int j = -1; j < 2; j++) { float id = floor(x) + float(j); float h = hash(float2(id, k * 3.)); float2 o = float2((id + .5 + (h - .5) * .5 - x) / s, line + .03 * (hash(float2(id, k + 9.)) - .5) - p.y); float rad = (.55 + .28 * h) / s; top = min(top, length(o * float2(1., 1.45)) - rad * .72); }
        float2 u = float2(x * 1.9, p.y * s * 2.5 + k * 3.); float puff = fbm(u + .5 * fbm(u * 1.7 + 4.)); float bump = fbm(u * 2.6 + puff * 1.5); float e = min(top, line + .015 - p.y) + (puff - .5) * .085 + (bump - .5) * .028; float m = smoothstep(.006, -.006, e); float lit = smoothstep(-.075, .0, e);
        float3 shade = mix(float3(.88, .66, .74), float3(.42, .42, .72), z); float3 glow = mix(float3(1., .87, .80), float3(.93, .82, .92), z); float near = exp(-abs(p.x - sun.x) * 3.); float3 col = mix(shade, glow, clamp(lit * .62 + smoothstep(.38, .68, puff) * .34 + (bump - .45) * .42, 0., 1.)) + near * lit * float3(.12, .07, .0) * (1. - z * .6); c = mix(c, col, m); }
    return c;
}
"""

    /** Bolle calde che salgono, si toccano e si fondono. */
    private const val LAVA = """
float3 scene(float2 p, float w) {
    float f = 0.; float2 g = float2(0.); float heat = 0.;
    for (int i = 0; i < 9; i++) { float n = float(i); float h = hash(float2(n, 3.)); float s = .045 + .075 * hash(float2(n, 8.)); float2 o = float2(w * (.5 + .36 * sin(t * (.05 + .04 * h) + n * 2.4)), .5 + .52 * sin(t * (.06 + .05 * hash(float2(n, 5.))) + n * 1.9)); float2 d = p - o; float q = dot(d, d) + .0006; float v = s * s / q; f += v; g -= 2. * v / q * d; heat += v * o.y; }
    float2 e = p - float2(w * .5, 1.08); f += .050 / (e.y * e.y * 9. + .12); f += .030 / ((p.y + .08) * (p.y + .08) * 9. + .12); heat = heat / max(f, .01);
    float3 bg = mix(float3(.17, .07, .27), float3(.36, .09, .28), p.y); bg += float3(.80, .25, .22) * smoothstep(.0, 1., f) * .30; float m = smoothstep(.97, 1.05, f); float3 warm = mix(float3(1., .36, .46), float3(1., .66, .30), smoothstep(.15, .95, p.y)); float2 nn = g / (length(g) + 9.) * pow(clamp(1. / f, 0., 1.), 1.7) * 1.25;
    float li = dot(nn, float2(-.45, -.75)); float3 col = warm * (.84 + .26 * li) + float3(1., .80, .55) * (1. - 1. / max(f, 1.)) * .20; col += pow(clamp(li, 0., 1.), 3.) * .55 * float3(1., .85, .75); col -= smoothstep(.2, -.85, li) * float3(.12, .16, .02); return mix(bg, col, m);
}
"""

    /** Tramonto elettrico, anni Ottanta. */
    private const val NEON = """
float3 scene(float2 p, float w) {
    float h = .60; float3 c = mix(float3(.035, .02, .12), float3(.28, .05, .36), smoothstep(.05, .60, p.y)); c += stars(p, 46., .80) * smoothstep(.5, .1, p.y); float2 s = p - float2(w * .5, .40); float d = length(s); c += float3(.95, .20, .60) * exp(-max(d - .15, 0.) * 8.) * .42;
    float u = (s.y + .15) / .30; float cut = step(.5, u) * step(fract(u * 9. - t * .10), .10 + .50 * (u - .45)); c = mix(c, mix(float3(1., .86, .36), float3(1., .20, .55), clamp(u * 1.05, 0., 1.)), smoothstep(.152, .149, d) * (1. - cut));
    float x = p.x * 7. + 3.; float id = floor(x); float a = hash(float2(id, 2.)); float b = hash(float2(id + 1., 2.)); float edge = smoothstep(.05, .32, abs(p.x - w * .5)); float r1 = h - .012 - mix(a, b, fract(x)) * .13 * edge; float r2 = h - .012 - mix(b, a, fract(x)) * .05 * edge; if (p.y < h) { c = mix(c, float3(.10, .03, .20), smoothstep(-.001, .001, p.y - r1)); c += float3(.25, .85, 1.) * smoothstep(.0035, .0, abs(p.y - r1)) * .85 * edge; c = mix(c, float3(.06, .02, .14), smoothstep(-.001, .001, p.y - r2)); c += float3(.95, .30, .85) * smoothstep(.0028, .0, abs(p.y - r2)) * .55 * edge; return c; }
    float z = p.y - h; float dep = .16 / (z + .008); float2 g = float2((p.x - w * .5) * dep * 6., dep * 2.6 + t * .55); float px = dep * 6. / r.y; float pz = 2.6 * dep / (z + .008) / r.y; float2 f = abs(fract(g) - .5); float lx = smoothstep(.5 - .020 - px * 1.6, .5, f.x) * smoothstep(.55, .12, px); float lz = smoothstep(.5 - .030 - pz * 1.6, .5, f.y) * smoothstep(.75, .20, pz);
    c = mix(float3(.17, .03, .27), float3(.04, .015, .11), smoothstep(.0, .22, z)); c += float3(1., .28, .80) * max(lx, lz) * (.40 + .60 * smoothstep(.0, .2, z)); c += (exp(-f.x * -9. - 4.5) * .16 + exp(-f.y * -9. - 4.5) * .16) * float3(.8, .2, .8); c += float3(1., .45, .75) * exp(-z * 34.) * .75; c += float3(1., .40, .60) * exp(-pow((p.x - w * .5) * 7., 2.)) * exp(-z * 7.) * .22; return c;
}
"""

    /** Un bosco di sera, con la luce tra i tronchi e le lucciole. */
    private const val WOODS = """
float3 scene(float2 p, float w) {
    float2 sun = float2(w * .56, .30); float d = length((p - sun) * float2(1., .8)); float3 c = mix(float3(.055, .15, .17), float3(.60, .78, .50), exp(-d * 3.4)); c = mix(c, float3(.92, .95, .66), exp(-d * 8.) * .75);
    for (int i = 0; i < 5; i++) { float k = float(i); float z = k / 4.; float3 fog = mix(float3(.40, .60, .44), float3(.06, .15, .16), z) * (.45 + .75 * exp(-d * 2.6)); float3 bark = mix(fog, float3(.012, .042, .050), .28 + .68 * z); float n = 9.5 - k * 1.75; float x = p.x * n + k * 3.7;
        for (int j = 0; j < 2; j++) { float xx = x + float(j) * .5; float id = floor(xx); float h = hash(float2(id, k + float(j) * 7.)); if (h > .34) { float bend = sin(p.y * 2.2 + h * 9.) * .05 + (p.y - .5) * (h - .67) * .28; float r1 = (.050 + .060 * hash(float2(id, k + 3.))) * (1. + .9 * smoothstep(.62, .95, p.y - .02 * k)); float dx = fract(xx) - .5 - bend; float m = smoothstep(r1, r1 - .012 * n / 5., abs(dx)); c = mix(c, bark + fog * .30 * smoothstep(.3, 1., dx * sign(sun.x - p.x) / r1), m); } }
        float leaf = fbm(float2(p.x * (6. - k * .5) + k * 5., p.y * (6.5 - k * .6) + k * 2. + sin(t * .3 + k) * .03)); float crown = smoothstep(.50, .56, leaf + (.18 - .035 * k - p.y) * 1.9); c = mix(c, bark * 1.06, crown * (.55 + .4 * z));
        float gr = .70 + k * .070 - .05 * noise(float2(p.x * 3. + k * 9., k)) - .012 * noise(float2(p.x * 60., k)) * noise(float2(p.x * 9., k + 3.)); c = mix(c, mix(bark, fog, .40 * (1. - z) * smoothstep(.09, .0, p.y - gr) + .1), smoothstep(-.001, .003, p.y - gr)); }
    float a = (p.x - sun.x + .10) / (p.y + .38); float ray = smoothstep(.42, .78, noise(float2(a * 17. + t * .03, t * .05))) * smoothstep(.95, .15, p.y) * exp(-abs(a + .02) * 2.4); c += ray * float3(.80, .85, .45) * .27; c += fbm(float2(p.x * 3. + t * .04, p.y * 6.)) * smoothstep(.34, .0, abs(p.y - .73)) * float3(.20, .32, .22) * .42;
    for (int i = 0; i < 3; i++) { float n = float(i); float s = 5. + n * 3.; float2 g = p * s + n * 3.1; float2 id = floor(g); float h = hash(id + n * 11.); if (h > .56) { float2 o = .5 + .30 * float2(sin(t * (.25 + .3 * h) + h * 30.), cos(t * (.2 + .3 * h) + h * 17.)); float q = length(fract(g) - o); float blink = pow(.5 + .5 * sin(t * (.7 + h) + h * 50.), 2.); c += float3(1., .90, .40) * (exp(-q * 11.) * .42 + smoothstep(.040, .015, q) * .95) * blink * (1. - n * .18) * smoothstep(.16, .40, p.y); } }
    return c;
}
"""

    /** Onde di carta ritagliata, una sopra l'altra. */
    private const val PAPER = """
float3 tone(float k) { return k < .5 ? float3(1., .93, .84) : k < 1.5 ? float3(1., .80, .66) : k < 2.5 ? float3(1., .64, .50) : k < 3.5 ? float3(.95, .47, .45) : k < 4.5 ? float3(.76, .36, .50) : k < 5.5 ? float3(.52, .30, .54) : k < 6.5 ? float3(.33, .26, .52) : float3(.19, .19, .40); }
float3 scene(float2 p, float w) {
    float3 c = float3(1., .96, .90); float2 s = p - float2(w * .68, .19); float d = length(s); c *= 1. - .16 * smoothstep(.135, .085, length(s - float2(.006, .012))); c = mix(c, float3(1., .72, .47), smoothstep(.092, .090, d)); c = mix(c, float3(1., .80, .56), smoothstep(.066, .064, d) );
    for (int i = 0; i < 8; i++) { float k = float(i); float y = .27 + k * .092; float sp = t * (.05 + .012 * k) * (mod(k, 2.) < .5 ? 1. : -1.); float line = y + .032 * sin(p.x * (6.2 - k * .25) + k * 1.9 + sp) + .013 * sin(p.x * 12.5 + k * 4.1 - sp * 1.4); float slope = .032 * (6.2 - k * .25) * cos(p.x * (6.2 - k * .25) + k * 1.9 + sp) + .013 * 12.5 * cos(p.x * 12.5 + k * 4.1 - sp * 1.4); float e = (p.y - line) / sqrt(1. + slope * slope);
        c *= 1. - .34 * smoothstep(-.036, .0, e) * step(e, 0.) ; float3 col = tone(k); col *= .985 + .03 * noise(p * 260.) + .05 * smoothstep(.12, .0, e); col += smoothstep(.0035, .0008, abs(e - .0016)) * .10; c = mix(c, col, smoothstep(-.0009, .0009, e)); }
    return c;
}
"""
}
