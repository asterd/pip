package app.pip

/** Il disegno delle scene, nel linguaggio della scheda grafica (AGSL). In ogni scena l'altezza dello schermo vale 1, con lo zero in alto. */
internal object Shaders {
    private const val BASE = """
uniform float2 r; uniform float t; uniform float hour; uniform float3 tap; uniform float slide;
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
    p -= d / max(l, .001) * ring * .035; p.x += slide * .05;
    float3 c = scene(p, w) + ring * float3(.10, .11, .13);
    c += (hash(xy + fract(t) * 60.) - .5) * .014;
    return half4(half3(clamp(c, 0., 1.)), 1.);
}
"""
    fun of(s: Scene) = BASE + when (s) { Scene.AURORA -> AURORA; Scene.GALAXY -> GALAXY; Scene.HILLS -> HILLS; Scene.DEEP -> DEEP; Scene.RAIN -> RAIN; else -> SILK }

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
        float line = .50 + k * .088 - (.10 - k * .008) * (fbm(float2(p.x * f + k * 13.7 + slide * k * .12, k * 3.1)) - .28) - .018 * sin(p.x * (5. + k) + k * 2.);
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
}
