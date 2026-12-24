#ifndef REX_ORE_FX_GLSL
#define REX_ORE_FX_GLSL

// Everything that glows, burns, spins or floats around an ore. Each quad shows one look, drawn by formula, so it is smooth
// at any distance. The game and art/ores/preview.py share this file.
//
// uv     -1 to 1 across the quad, y up
// a, b   the two colours; a.a is the strength
// p      two settings from 0 to 1 whose meaning depends on the look
// seed   different for each quad
// t      seconds
// cam    turns directions as the camera sees them into those of the world
// view   from the camera to this place, in the world, not normalised
// middle of a quad that faces the camera, from the camera
// open   a bit for each side of the ore that can be seen
// Returns light to add in rgb, and in a how much of the background it hides.

#define LOOK_GLOW 0
#define LOOK_STAR 1
#define LOOK_ORB 2
#define LOOK_RING 3
#define LOOK_SMOKE 4
#define LOOK_FLAME 5
#define LOOK_RAYS 6
#define LOOK_BOLT 7
#define LOOK_SPARK 8
#define LOOK_BUBBLE 9
#define LOOK_HEXAGON 10
#define LOOK_SHARD 11
#define LOOK_SNOWFLAKE 12
#define LOOK_GLYPH 13
#define LOOK_SQUARE 14
#define LOOK_CRESCENT 15
#define LOOK_LEAF 16
#define LOOK_ORBIT 17
#define LOOK_AURA 18
#define LOOK_BEAM 19
#define LOOK_FACE_PLASMA 30
#define LOOK_FACE_VEINS 31
#define LOOK_FACE_GLITTER 32
#define LOOK_FACE_SWIRL 33
#define LOOK_FACE_RIM 34
#define LOOK_FACE_CAUSTIC 35
#define LOOK_FACE_SHEEN 36
#define LOOK_FACE_RAINBOW 37
#define LOOK_FACE_GLOW 38

const float TAU = 6.2831853;

float fx_hash(float x) {
    x = fract(x * 0.1031);
    x *= x + 33.33;
    return fract(x * (x + x));
}

float fx_hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

vec2 fx_hash2(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    q += dot(q, q.yzx + 33.33);
    return fract((q.xx + q.yz) * q.zy);
}

float fx_hash(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}

float fx_noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = p - i;
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(fx_hash(i), fx_hash(i + vec2(1.0, 0.0)), f.x), mix(fx_hash(i + vec2(0.0, 1.0)), fx_hash(i + vec2(1.0, 1.0)), f.x), f.y);
}

float fx_noise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = p - i;
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(fx_hash(i), fx_hash(i + vec3(1, 0, 0)), f.x), mix(fx_hash(i + vec3(0, 1, 0)), fx_hash(i + vec3(1, 1, 0)), f.x), f.y),
            mix(mix(fx_hash(i + vec3(0, 0, 1)), fx_hash(i + vec3(1, 0, 1)), f.x), mix(fx_hash(i + vec3(0, 1, 1)), fx_hash(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

float fx_fbm(vec3 p) {
    return 0.533 * fx_noise(p) + 0.267 * fx_noise(p * 2.03 + 7.1) + 0.133 * fx_noise(p * 4.1 + 3.7) + 0.067 * fx_noise(p * 8.3 + 1.3);
}

vec2 fx_turn(vec2 v, float angle) {
    float c = cos(angle);
    float s = sin(angle);
    return vec2(c * v.x - s * v.y, s * v.x + c * v.y);
}

vec3 fx_axis(float n) {
    float z = fx_hash(n) * 2.0 - 1.0;
    float angle = fx_hash(n + 17.0) * TAU;
    return vec3(sqrt(1.0 - z * z) * vec2(cos(angle), sin(angle)), z);
}

vec3 fx_spin(vec3 v, vec3 axis, float angle) {
    float c = cos(angle);
    return v * c + cross(axis, v) * sin(angle) + axis * dot(axis, v) * (1.0 - c);
}

vec3 fx_hue(float h) {
    return 0.5 + 0.5 * cos(TAU * (h + vec3(0.0, 0.333, 0.667)));
}

// Strong light turns white in its middle, as in a camera, but less so if the colour is a deep one
vec3 fx_hot(vec3 color, float light) {
    float pale = min(color.r, min(color.g, color.b)) / max(max(color.r, max(color.g, color.b)), 0.01);
    return color * light + max(light - 1.0, 0.0) * mix(0.2, 0.6, pale);
}

// How steep a line may be, so that it is never thinner than a pixel. Such lines would flicker from afar.
float fx_thin(float steep, float pixel) {
    return 1.0 / (1.0 / steep + pixel * 0.8);
}

float fx_edge(float r) {
    float e = clamp(1.0 - r, 0.0, 1.0);
    return e * e * (3.0 - 2.0 * e);
}

float fx_voronoi(vec2 x, float t, out float id) {
    vec2 n = floor(x);
    vec2 f = x - n;
    vec2 nearest = vec2(0.0);
    float best = 8.0;
    for (int j = -1; j <= 1; j++) {
        for (int i = -1; i <= 1; i++) {
            vec2 g = vec2(i, j);
            vec2 h = fx_hash2(n + g);
            vec2 r = g + 0.5 + 0.38 * sin(t + TAU * h) - f;
            float d = dot(r, r);
            if (d < best) {
                best = d;
                nearest = r;
                id = h.x;
            }
        }
    }
    float edge = 8.0;
    for (int j = -1; j <= 1; j++) {
        for (int i = -1; i <= 1; i++) {
            vec2 g = vec2(i, j);
            vec2 r = g + 0.5 + 0.38 * sin(t + TAU * fx_hash2(n + g)) - f;
            vec2 between = r - nearest;
            if (dot(between, between) > 0.0001) {
                edge = min(edge, dot(0.5 * (nearest + r), normalize(between)));
            }
        }
    }
    return edge;
}

// p.x: how hot the middle is. p.y: how much it flickers
vec4 fx_glow(vec2 uv, vec4 a, vec3 b, vec2 p, float seed, float t) {
    float r = length(uv);
    float flicker = 1.0 - p.y * 0.5 * fx_noise(vec2(t * 2.5, seed));
    float light = exp(-r * r * 4.0) * 0.6 + exp(-r * r * 22.0) * p.x;
    vec3 color = mix(b, a.rgb, exp(-r * r * 6.0));
    return vec4(fx_hot(color, light * flicker) * fx_edge(r) * a.a, exp(-r * r * 4.0) * fx_edge(r) * 0.6 * a.a);
}

// p.x: how long the spikes are. p.y: 0 for a round flare, 1 for a clean four-pointed star
vec4 fx_star(vec2 uv, vec4 a, vec3 b, vec2 p, float seed, float t) {
    float r = length(uv);
    float angle = atan(uv.y, uv.x);
    float rays = 0.0;
    for (int i = 0; i < 3; i++) {
        float n = 5.0 + 4.0 * float(i);
        float wobble = fx_noise(vec2(t * 1.7 + seed, float(i) * 9.0)) * 3.0;
        float reach = 0.35 + 0.65 * fx_noise(vec2(cos(angle + wobble) * 2.0 + seed, sin(angle + wobble) * 2.0 + t * 2.2));
        rays += pow(abs(cos(angle * n * 0.5 + seed + float(i) + t * (0.25 - 0.2 * float(i)))), 26.0) * exp(-r * mix(11.0, 4.0, p.x) / reach);
    }
    vec2 q = abs(uv);
    float cross4 = exp(-q.x * 5.0 - q.y * 55.0) + exp(-q.y * 5.0 - q.x * 55.0);
    float light = exp(-r * r * 90.0) * 2.4 + exp(-r * 8.0) * 0.55 + mix(rays * 0.9, cross4 * 1.6, p.y);
    light *= 0.85 + 0.15 * sin(t * 7.0 + seed * 3.0);
    return vec4(fx_hot(mix(b, a.rgb, clamp(exp(-r * 5.0) * 1.4, 0.0, 1.0)), light) * fx_edge(r) * a.a, 0.0);
}

// A ball of energy, with threads of light that run around on its near and its far side.
// a: the inside, b: the threads and the rim. p.x: how many threads. p.y: how much of the background it hides
vec4 fx_orb(vec2 uv, vec4 a, vec3 b, vec2 p, float seed, float t, mat3 cam) {
    const float R = 0.8;
    float r = length(uv) / R;
    float pixel = fwidth(r);
    float rim = exp(-pow((r - 0.975) * fx_thin(30.0, pixel), 2.0));
    float halo = r > 1.0 ? exp(-(r - 1.0) * 14.0) * 0.45 * fx_edge(length(uv)) : 0.0;
    vec3 light = b * (rim * 1.05 + halo);
    float cover = smoothstep(1.02, 0.98, r);
    if (r < 1.0) {
        float z = sqrt(1.0 - r * r);
        vec3 near = cam * vec3(uv / R, z);
        vec3 far = cam * vec3(uv / R, -z);
        float threads = 0.0;
        float haze = 0.0;
        for (int i = 0; i < 12; i++) {
            float n = float(i) + seed * 7.0;
            float on = step(float(i), p.x * 12.0);
            vec3 axis = fx_spin(fx_axis(n), fx_axis(n + 50.0), t * (0.25 + 0.5 * fx_hash(n + 3.0)));
            vec3 head = fx_spin(fx_axis(n + 90.0), axis, t * (1.2 + fx_hash(n + 5.0)));
            float at = (fx_hash(n + 8.0) - 0.5) * 0.7;
            float width = fx_thin(mix(120.0, 20.0, pow(fx_hash(n + 11.0), 2.0)), pixel);
            float dn = abs(dot(near, axis) - at);
            float df = abs(dot(far, axis) - at);
            threads += on * (exp(-dn * width) * smoothstep(-0.5, 0.9, dot(near, head)) + 0.5 * exp(-df * width) * smoothstep(-0.5, 0.9, dot(far, head)));
            haze += on * (exp(-dn * 9.0) + 0.5 * exp(-df * 9.0)) / 12.0;
        }
        float mist = fx_fbm(near * 2.3 + vec3(0.0, t * 0.25, seed));
        float swirl = 0.35 + 0.65 * smoothstep(0.35, 0.75, mist);
        float inside = smoothstep(1.0, 0.92, r);
        light += a.rgb * (0.34 + 0.55 * pow(r, 4.0) + 1.5 * haze) * swirl * inside;
        light += (mix(b, vec3(1.0), 0.3) * threads * 0.6 + a.rgb * threads * 0.5) * inside;
        light += fx_hot(mix(a.rgb, vec3(1.0), 0.55), exp(-r * r * 26.0) * (1.6 + 0.25 * sin(t * 3.0 + seed)) + exp(-r * r * 7.0) * 0.4);
    }
    return vec4(light * a.a, cover * p.y * a.a);
}

// A flat disc of thin streaks that run around, each with a tail. p.x: the inner edge. p.y: how full it is
vec4 fx_ring(vec2 uv, vec4 a, vec3 b, vec2 p, float seed, float t) {
    float r = length(uv);
    float pixel = fwidth(r);
    if (r > 1.0 || r < p.x * 0.85) {
        return vec4(0.0);
    }
    float angle = atan(uv.y, uv.x) / TAU;
    vec3 light = vec3(0.0);
    for (int i = 0; i < 24; i++) {
        float n = float(i) + seed * 5.0;
        float h = fx_hash(n);
        float at = mix(p.x, 0.96, h) + 0.02 * sin(angle * TAU + n * 2.4);
        float d = abs(r - at);
        if (d < 0.09 && float(i) < 2.0 + p.y * 22.0) {
            float width = mix(280.0, 55.0, pow(fx_hash(n + 4.0), 3.0));
            float run = fract(angle - t * (0.75 - 0.45 * h) + fx_hash(n + 7.0));
            float tail = pow(run, mix(1.2, 5.0, fx_hash(n + 9.0))) * smoothstep(1.0, 0.985, run);
            light += mix(a.rgb, b, step(0.6, fx_hash(n + 13.0))) * tail * (0.35 + 0.65 * fx_hash(n + 15.0)) * (fx_thin(width, pixel) / width * exp(-d * fx_thin(width, pixel)) + 0.12 * exp(-d * 34.0));
        }
    }
    float dust = fx_noise(vec2(r * 46.0, seed)) * smoothstep(p.x * 0.95, p.x * 1.1, r) * smoothstep(1.0, 0.8, r);
    light += a.rgb * dust * 0.1 * p.y;
    return vec4(light * 1.35 * a.a, 0.0);
}

// One bright spot on a circle, with a long tail behind it. p.x: how long the tail is. p.y: how many of them
vec4 fx_orbit(vec2 uv, vec4 a, vec3 b, vec2 p, float seed, float t) {
    float r = length(uv);
    float d = abs(r - 0.9);
    float pixel = fwidth(r);
    if (d > 0.1) {
        return vec4(0.0);
    }
    float count = 1.0 + floor(p.y * 5.0);
    float run = fract((atan(uv.y, uv.x) / TAU - t * 0.4) * count + fx_hash(seed));
    float tail = pow(clamp((run - 1.0) / max(p.x, 0.01) + 1.0, 0.0, 1.0), 2.0) * smoothstep(1.0, 0.99, run);
    float thin = fx_thin(mix(260.0, 90.0, tail), pixel);
    float line = exp(-d * thin) + 0.2 * exp(-d * 30.0);
    vec3 light = mix(b, a.rgb, tail) * line * tail * 1.5;
    float head = min(run, 1.0 - run) * TAU / count * 0.9;
    light += fx_hot(a.rgb, 1.3 * exp(-(d * d + head * head) * 1500.0));
    return vec4(light * a.a, 0.0);
}

// p.x: 0 for glowing fog, 1 for smoke that hides what is behind it. p.y: how torn it is
vec4 fx_smoke(vec2 uv, vec4 a, vec3 b, vec2 p, float seed, float t) {
    float r = length(uv);
    vec3 q = vec3(uv * 1.5, seed * 3.1 + t * 0.12);
    vec2 bend = vec2(fx_noise(q * 1.3 + 5.0), fx_noise(q * 1.3 + 11.0)) - 0.5;
    float mist = fx_fbm(q + vec3(bend * 1.6 + vec2(0.0, -t * 0.22), 0.0));
    float thick = smoothstep(0.24, 0.24 + mix(0.42, 0.22, p.y), mist) * fx_edge(r);
    vec3 color = mix(b, a.rgb, smoothstep(0.35, 0.7, mist));
    return vec4(color * thick * a.a, thick * p.x * a.a);
}

// Licks upwards. a: the hot middle, b: the outside. p.x: how much of the background it hides. p.y: how wild it is
vec4 fx_flame(vec2 uv, vec4 a, vec3 b, vec2 p, float seed, float t) {
    float up = uv.y * 0.5 + 0.5;
    vec2 q = vec2(uv.x * 2.2, up * 1.7 - t * 1.25);
    float bend = (fx_noise(vec3(q * 1.2, seed + t * 0.35)) - 0.5) * (0.4 + p.y) * up;
    float x = uv.x + bend;
    float width = mix(0.85, 0.05, pow(up, 0.9)) * smoothstep(0.0, 0.14, up);
    float body = 1.0 - abs(x) / max(width, 0.001);
    float torn = fx_fbm(vec3(q * vec2(1.6, 1.3), seed));
    float heat = clamp(body * 0.9 + (torn - 0.55) * (1.7 + 1.6 * up), 0.0, 1.0) * smoothstep(1.0, 0.55, up);
    float light = smoothstep(0.02, 0.6, heat);
    vec3 color = mix(b, a.rgb, smoothstep(0.35, 0.95, heat));
    return vec4(fx_hot(color, light * (0.7 + 0.55 * smoothstep(0.6, 1.0, heat))) * a.a, light * p.x * a.a);
}

// Light that bursts out of the middle. p.x: where it starts. p.y: how fine the rays are
vec4 fx_rays(vec2 uv, vec4 a, vec3 b, vec2 p, float seed, float t) {
    float r = length(uv);
    vec2 d = uv / max(r, 0.001);
    float fine = mix(3.0, 11.0, p.y);
    float rays = fx_noise(vec3(d * fine, seed + t * 0.35)) * 0.6 + fx_noise(vec3(d * fine * 2.3, seed + 9.0 - t * 0.5)) * 0.4;
    rays = pow(smoothstep(0.25, 0.85, rays), 1.6);
    float reach = smoothstep(p.x * 0.7, p.x * 1.05, r) * pow(clamp(1.0 - (r - p.x) / max(1.0 - p.x, 0.01), 0.0, 1.0), 1.8);
    float light = reach * (0.18 + 1.25 * rays);
    return vec4(mix(b, a.rgb, reach) * light * fx_edge(r * 0.98) * a.a, min(light, 1.0) * 0.5 * a.a);
}

// Lightning along the quad, from left to right. p.x: how jagged it is. p.y: how often it strikes
vec4 fx_bolt(vec2 uv, vec4 a, vec3 b, vec2 p, float seed, float t) {
    float strike = floor(t * 14.0 + seed);
    float on = step(1.0 - mix(0.15, 1.0, p.y), fx_hash(vec2(floor(t * 5.0 + seed), seed)));
    float ends = 1.0 - uv.x * uv.x;
    float d = 9.0;
    vec2 from = vec2(-1.0, 0.0);
    for (int i = 1; i <= 8; i++) {
        float x = float(i) / 4.0 - 1.0;
        vec2 to = vec2(x + (fx_hash(vec2(float(i) + 40.0, strike + seed)) - 0.5) * 0.15, (fx_hash(vec2(float(i), strike + seed)) - 0.5) * (1.0 - x * x) * (0.35 + p.x));
        if (i == 8) {
            to = vec2(1.0, 0.0);
        }
        vec2 way = to - from;
        vec2 q = uv - from;
        d = min(d, length((q - way * clamp(dot(q, way) / dot(way, way), 0.0, 1.0)) * vec2(1.3, 1.0)));
        from = to;
    }
    float light = exp(-d * fx_thin(45.0, fwidth(uv.y))) * 2.2 + exp(-d * 7.0) * 0.55;
    return vec4(fx_hot(mix(b, a.rgb, exp(-d * 20.0)), light) * on * smoothstep(0.0, 0.12, ends) * smoothstep(1.0, 0.7, abs(uv.y)) * a.a, 0.0);
}

// A small light. p.x: how large its bright middle is. p.y: how long it is drawn out along x
vec4 fx_spark(vec2 uv, vec4 a, vec3 b, vec2 p) {
    float tail = mix(1.0, smoothstep(-1.0, 0.9, uv.x), p.y);
    vec2 q = vec2(uv.x, uv.y * mix(1.0, 2.6, p.y));
    float r = length(q);
    float light = exp(-r * r * mix(40.0, 7.0, p.x)) * 1.6 + exp(-r * 3.5) * 0.55;
    return vec4(fx_hot(mix(b, a.rgb, exp(-r * r * 9.0)), light * tail) * fx_edge(length(uv)) * a.a, min(light * tail, 1.0) * fx_edge(length(uv)) * 0.6 * a.a);
}

float fx_shape(int look, vec2 uv, float seed) {
    vec2 q = abs(uv);
    if (look == LOOK_BUBBLE) {
        return abs(length(uv) - 0.6) - 0.05;
    }
    if (look == LOOK_HEXAGON) {
        return abs(max(q.x * 0.866 + q.y * 0.5, q.y) - 0.58) - 0.06;
    }
    if (look == LOOK_SHARD) {
        return max(q.x * 1.6 + uv.y * 0.55, -uv.y) - 0.42;
    }
    if (look == LOOK_SQUARE) {
        return max(q.x, q.y) - 0.5;
    }
    if (look == LOOK_CRESCENT) {
        return max(length(uv) - 0.66, 0.56 - length(uv - vec2(0.26, 0.1)));
    }
    if (look == LOOK_LEAF) {
        return length(vec2(q.x + 0.55, uv.y * 0.85)) - 0.8;
    }
    if (look == LOOK_SNOWFLAKE) {
        float sector = TAU / 6.0;
        float angle = mod(atan(uv.y, uv.x) + sector * 0.5, sector) - sector * 0.5;
        vec2 s = length(uv) * vec2(cos(angle), abs(sin(angle)));
        float arm = max(s.y - 0.035, s.x - 0.72);
        float twig = 1.0;
        for (int i = 0; i < 2; i++) {
            vec2 v = s - vec2(0.28 + 0.22 * float(i), 0.0);
            float along = clamp(dot(v, vec2(0.5, 0.866)), 0.0, 0.24 - 0.08 * float(i));
            twig = min(twig, length(v - vec2(0.5, 0.866) * along) - 0.03);
        }
        return min(arm, twig);
    }
    // A sign that nobody can read: strokes between the points of a small grid
    float d = 1.0;
    for (int i = 0; i < 5; i++) {
        vec2 from = (floor(fx_hash2(vec2(seed, float(i))) * 3.0) - 1.0) * vec2(0.36, 0.5);
        vec2 to = (floor(fx_hash2(vec2(seed + 31.0, float(i))) * 3.0) - 1.0) * vec2(0.36, 0.5);
        to = i % 2 == 0 ? vec2(from.x, to.y) : vec2(to.x, from.y);
        vec2 along = to - from;
        float h = clamp(dot(uv - from, along) / max(dot(along, along), 0.001), 0.0, 1.0);
        d = min(d, length(uv - from - along * h) - 0.07);
    }
    return d;
}

// Snowflakes, hexagons and so on, with a glow around them. p.x: how filled they look. p.y: how strong the glow is
vec4 fx_solid(int look, vec2 uv, vec4 a, vec3 b, vec2 p, float seed) {
    float d = fx_shape(look, uv, seed);
    float soft = max(fwidth(d), 0.02);
    float body = smoothstep(soft, -soft, d);
    vec3 color = mix(a.rgb, vec3(1.0), 0.35 * p.x * smoothstep(0.0, -0.2, d));
    float glow = exp(-max(d, 0.0) * 7.0) * 0.55 * p.y * fx_edge(length(uv) * 0.95);
    return vec4((color * body + b * glow) * a.a, body * p.x * a.a);
}

// How close the line of sight comes to the sides of a cube around `middle`, 0 on them. From all that can be seen, open has
// a bit for each of them, in the order down, up, north, south, west, east. at: the closest place, from the middle
float fx_near(int open, vec3 way, vec3 middle, out vec3 at) {
    float nearest = 9.0;
    at = vec3(0.0);
    for (int side = 0; side < 6; side++) {
        int axis = side < 2 ? 1 : side < 4 ? 2 : 0;
        float sign = (side & 1) == 0 ? -1.0 : 1.0;
        vec3 plate = vec3(0.0);
        plate[axis] = 0.5 * sign;
        // Those that look away are behind the others
        if ((open >> side & 1) == 0 || (middle[axis] + plate[axis]) * sign > 0.0) {
            continue;
        }
        vec3 room = vec3(0.5);
        room[axis] = 0.0;
        // The distance only falls and then rises along the line, so halving finds the closest place
        float low = 0.0;
        float high = length(middle) + 2.0;
        vec3 q = vec3(0.0);
        for (int i = 0; i < 14; i++) {
            float mid = (low + high) * 0.5;
            q = way * mid - middle - plate;
            if (dot(way, q - clamp(q, -room, room)) < 0.0) {
                low = mid;
            } else {
                high = mid;
            }
        }
        float d = length(q - clamp(q, -room, room));
        if (d < nearest) {
            nearest = d;
            at = q + plate;
        }
    }
    return nearest < 0.002 ? 0.0 : nearest;
}

// Light around the block that follows the shape of its open sides. The quad reaches one block or more from the middle.
// p.x: how far it reaches. p.y: 0 for a calm glow, 1 for wild flames
vec4 fx_aura(vec2 uv, vec4 a, vec3 b, vec2 p, float seed, float t, vec3 view, vec3 middle, int open) {
    vec3 place;
    float d = fx_near(open, normalize(view), middle, place);
    vec3 up = place * 2.6 - vec3(0.0, t * 1.1, 0.0);
    float torn = fx_fbm(up + seed);
    float reach = mix(0.1, 0.42, p.x) * mix(1.0, smoothstep(0.25, 0.75, torn) * 1.7, p.y);
    float light = exp(-d / max(reach * 0.45, 0.01)) * 0.9;
    light *= smoothstep(1.0, 0.75, length(uv)) * mix(1.0, 0.45 + torn, p.y);
    // Weaker in front of the block itself, so that it can still be seen
    light *= d == 0.0 ? 0.04 : 1.0;
    return vec4(fx_hot(mix(b, a.rgb, exp(-d * 9.0)), light) * a.a, light * 0.5 * a.a);
}

// A pillar of light along y. p.x: how wide its middle is. p.y: how fast streaks run up in it
vec4 fx_beam(vec2 uv, vec4 a, vec3 b, vec2 p, float seed, float t) {
    float up = uv.y * 0.5 + 0.5;
    float x = abs(uv.x);
    float streak = fx_noise(vec2(uv.x * 9.0 + seed, up * 1.4 - t * mix(0.4, 3.0, p.y)));
    float light = exp(-x * x * mix(60.0, 7.0, p.x)) * (0.35 + 0.9 * smoothstep(0.35, 0.8, streak));
    return vec4(mix(b, a.rgb, exp(-x * 5.0)) * light * pow(1.0 - up, 1.2) * smoothstep(0.0, 0.05, up) * smoothstep(1.0, 0.75, x) * a.a, 0.0);
}

// The way the camera looks at a side of a cube, with z into the block. side: 0 to 5 for down, up, north, south, west, east
vec3 fx_into(int side, vec3 view) {
    vec3 v = normalize(view);
    vec3 q = side == 0 ? vec3(v.x, v.z, v.y) : side == 1 ? vec3(v.x, -v.z, -v.y) : side == 2 ? vec3(-v.x, v.y, v.z)
            : side == 3 ? vec3(v.x, v.y, -v.z) : side == 4 ? vec3(v.z, v.y, v.x) : vec3(-v.z, v.y, -v.x);
    return vec3(q.xy, max(q.z, 0.25));
}

// Looks for the sides of a cube. seed holds the side in its whole part
vec4 fx_face(int look, vec2 uv, vec4 a, vec3 b, vec2 p, float seed, float t, vec3 view) {
    int side = int(seed) % 6;
    float s = seed * 3.7;
    vec3 into = fx_into(side, view);
    float border = 1.0 - max(abs(uv.x), abs(uv.y));
    if (look == LOOK_FACE_PLASMA) {
        // Clouds of energy, some deeper than others. p.x: how fine. p.y: how much of the block it hides
        vec2 q = uv * mix(0.9, 3.2, p.x);
        vec2 deep = q + into.xy / into.z * 0.6;
        float one = fx_fbm(vec3(q, t * 0.3 + s) + vec3(fx_noise(vec3(q, t * 0.2)) * 1.4, 0.0, 0.0));
        float two = fx_fbm(vec3(deep * 1.4, s + 7.0 - t * 0.22));
        float light = smoothstep(0.3, 0.75, one) * 0.75 + smoothstep(0.45, 0.8, two) * 0.6;
        vec3 color = mix(b, a.rgb, smoothstep(0.35, 0.7, one));
        return vec4(fx_hot(color, light * 1.1) * a.a, p.y * a.a);
    }
    if (look == LOOK_FACE_VEINS) {
        // Cracks with light that runs through them. p.x: how fine. p.y: how fast
        float id;
        float d = fx_voronoi(uv * mix(1.2, 4.0, p.x) + s, t * 0.25 * p.y, id);
        float pulse = 0.55 + 0.45 * sin(t * (1.0 + 3.0 * p.y) + id * TAU + uv.x * 2.0);
        float width = mix(26.0, 13.0, p.x);
        return vec4(fx_hot(mix(b, a.rgb, exp(-d * width)), exp(-d * width) * 1.25 * pulse + exp(-d * 5.0) * 0.28) * a.a, 0.0);
    }
    if (look == LOOK_FACE_GLITTER) {
        // Stars inside of the block, at different depths. p.x: how many. p.y: how large
        vec3 light = vec3(0.0);
        for (int i = 0; i < 4; i++) {
            float depth = 0.1 + 0.42 * float(i);
            vec2 q = (uv + into.xy / into.z * depth) * mix(1.6, 4.2, p.x) + float(i) * 11.3 + s;
            vec2 cell = floor(q);
            vec2 h = fx_hash2(cell);
            vec2 v = q - cell - 0.25 - 0.5 * h;
            float twinkle = pow(max(sin(t * (0.8 + 1.6 * h.x) + h.y * 40.0), 0.0), 6.0);
            float size = mix(7.0, 2.4, p.y) * (1.0 + 0.4 * float(i));
            vec2 k = abs(v) * size;
            float star = exp(-dot(v, v) * size * size * 6.0) * 1.5 + exp(-k.x * 1.6 - k.y * 16.0) + exp(-k.y * 1.6 - k.x * 16.0);
            light += mix(a.rgb, b, step(0.5, fx_hash(h.x * 91.0))) * star * twinkle;
        }
        return vec4(light * 1.5 * smoothstep(0.0, 0.05, border) * a.a, 0.0);
    }
    if (look == LOOK_FACE_SWIRL) {
        // p.x: how many arms. p.y: how tight
        float r = length(uv);
        float arms = floor(1.0 + p.x * 4.0);
        float wave = sin(atan(uv.y, uv.x) * arms + log(max(r, 0.03)) * mix(2.0, 7.0, p.y) - t * 2.2);
        float light = smoothstep(0.1, 0.95, wave) * smoothstep(1.05, 0.25, r) + exp(-r * r * 16.0) * 0.9;
        return vec4(fx_hot(mix(b, a.rgb, light), light) * a.a, 0.0);
    }
    if (look == LOOK_FACE_RIM) {
        // Glowing edges. p.x: how wide. p.y: how much it pulses
        float pulse = 1.0 - p.y * (0.5 + 0.5 * sin(t * 2.0 + seed * 0.1));
        float light = exp(-border * mix(26.0, 5.0, p.x));
        return vec4(fx_hot(mix(b, a.rgb, light), light * 1.2) * pulse * a.a, 0.0);
    }
    if (look == LOOK_FACE_CAUSTIC) {
        // Light as on the ground of a pool. p.x: how fine. p.y: how fast
        vec2 q = uv * mix(1.6, 5.0, p.x) + s;
        float time = t * mix(0.4, 1.6, p.y);
        q += 0.35 * vec2(sin(q.y * 2.3 + time), cos(q.x * 2.1 - time * 0.8));
        float id;
        float one = fx_voronoi(q, time * 0.7, id);
        float two = fx_voronoi(q * 0.8 + 17.0, time * 0.9 + 5.0, id);
        float waves = exp(-one * 8.0) * 0.85 + exp(-two * 8.0) * 0.55;
        return vec4(fx_hot(mix(b, a.rgb, clamp(waves, 0.0, 1.0)), waves) * a.a, 0.0);
    }
    if (look == LOOK_FACE_SHEEN) {
        // A shine that passes over it from time to time, and depends on where you stand. p.x: how wide. p.y: how often
        float across = uv.x * 0.7 + uv.y * 0.7 + dot(into.xy, vec2(1.3)) + s * 0.01;
        float pass = fract(t * mix(0.08, 0.35, p.y) + s * 0.13) * 6.0 - 3.0;
        float d = abs(across - pass);
        float light = exp(-d * d * mix(40.0, 5.0, p.x)) + 0.4 * exp(-pow(d - 0.35, 2.0) * 90.0);
        return vec4(mix(b, a.rgb, light) * light * a.a, 0.0);
    }
    if (look == LOOK_FACE_RAINBOW) {
        // Colours of oil on water that change with the way you look at it. p.x: how many bands. p.y: how much it hides
        float film = fx_fbm(vec3(uv * 1.3, s + t * 0.12)) * 2.0 + dot(into.xy, vec2(0.6, 0.8)) + t * 0.08;
        vec3 color = fx_hue(film * mix(0.4, 1.3, p.x));
        return vec4(mix(color, a.rgb, 0.25) * (0.5 + 0.5 * fx_noise(vec3(uv * 3.0, t * 0.4 + s))) * a.a, p.y * a.a);
    }
    // LOOK_FACE_GLOW: brightest in the middle, or at the edges with p.x 1. p.y: how much of the block it hides
    float r = length(uv);
    float light = mix(exp(-r * r * 1.8), 1.0 - exp(-r * r * 1.2), p.x) * (0.9 + 0.1 * sin(t * 2.0 + s));
    return vec4(fx_hot(mix(b, a.rgb, light), light * 1.25) * a.a, p.y * a.a);
}

vec4 ore_fx(int look, vec2 uv, vec4 a, vec3 b, vec2 p, float seed, float t, mat3 cam, vec3 view, vec3 middle, int open) {
    if (look >= LOOK_FACE_PLASMA) return fx_face(look, uv, a, b, p, seed, t, view);
    if (look == LOOK_GLOW) return fx_glow(uv, a, b, p, seed, t);
    if (look == LOOK_STAR) return fx_star(uv, a, b, p, seed, t);
    if (look == LOOK_ORB) return fx_orb(uv, a, b, p, seed, t, cam);
    if (look == LOOK_RING) return fx_ring(uv, a, b, p, seed, t);
    if (look == LOOK_ORBIT) return fx_orbit(uv, a, b, p, seed, t);
    if (look == LOOK_SMOKE) return fx_smoke(uv, a, b, p, seed, t);
    if (look == LOOK_FLAME) return fx_flame(uv, a, b, p, seed, t);
    if (look == LOOK_RAYS) return fx_rays(uv, a, b, p, seed, t);
    if (look == LOOK_BOLT) return fx_bolt(uv, a, b, p, seed, t);
    if (look == LOOK_SPARK) return fx_spark(uv, a, b, p);
    if (look == LOOK_AURA) return fx_aura(uv, a, b, p, seed, t, view, middle, open);
    if (look == LOOK_BEAM) return fx_beam(uv, a, b, p, seed, t);
    return fx_solid(look, uv, a, b, p, seed);
}

#endif
