#!/usr/bin/env python3
"""Agent Jones's Shader Graph materials, written as Spatial Editor scenes under
tools/shaders/AgentJonesShaders/Sources/Scenes and packed by tools/shaders/pack.ps1 into
app/src/main/assets/agentjonesshaders.bundle. The route and the builder are off-the-page's (graph.py;
D:/Source/Repos/PICO-SHADER-GRAPH.md).

  Hologram  the chapter 5 Vitruvian figure (props/vitruvian.glb), drawn as light. Additive (ADD, no depth write), so
            the dark parts add nothing over the real room:
              the look of an old projected hologram: pale blue, a fill with a brighter (fresnel) rim, coarse
              scan lines (object y, in model units: the figure is 0.9 tall), a stepped uneven flicker with
              rare drop-outs, slices that tear dark and slip sideways for an instant (a vertex offset), a bright
              band rolling down, and grain.
  Beam      the projector's cone of light under the figure (see beam()).
            Color is the tint; Gain the brightness (0.12 dim, 1 lit; a Color3 parameter does not pass 1, so
            brightness goes in Gain). One instance per part, so each part lights on its own.

  python -I tools/shaders/make_shaders.py      then pack: pwsh tools/shaders/pack.ps1
"""
import os
import sys

sys.path.insert(0, os.path.dirname(__file__))
from graph import Graph  # noqa: E402

PROJECT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "AgentJonesShaders")
SCENES = os.path.join(PROJECT, "Sources", "Scenes")
HOLO_BLUE = (0.22, 0.52, 1.0)


def additive(g, color):
    g.node("ND__unlit_surfaceshader", "surfaceshader", {"color": ("color3", color), "opacity": ("float", 1.0)}, name="Surface")
    g.blending, g.depth_write = "ADD", 0
    return g


def write_black_png(path, n=4):
    """An n x n opaque black PNG (the Slab's default text: none), written with the standard library."""
    import struct, zlib
    def chunk(kind, data):
        c = kind + data
        return struct.pack(">I", len(data)) + c + struct.pack(">I", zlib.crc32(c) & 0xFFFFFFFF)
    raw = b"".join(b"\x00" + b"\x00\x00\x00" * n for _ in range(n))
    png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", n, n, 8, 2, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(raw)) + chunk(b"IEND", b"")
    with open(path, "wb") as f:
        f.write(png)


def frac(g, x):
    """x - floor(x): right for negative x too (graph.fract is a modulo, for positive inputs only)."""
    return g.sub(x, g.floor(x))


def hash1(g, x):
    """A cheap pseudo-random 0..1 per value of x: frac(sin(x * 12.9898) * 43758.5453). Keep x small (wrap time)."""
    return frac(g, g.mul(g.sin(g.mul(x, 12.9898)), 43758.5453))


def hologram():
    """An old projected hologram: pale blue light with coarse scan lines, a stepped, uneven flicker with the odd
    drop-out, a bright interference band rolling down the figure, slices that tear dark for an instant, and grain."""
    g = Graph("Hologram", {"Gain": ("float", 0.12), "Color": ("color3", HOLO_BLUE)})
    t = g.node("ND_time_float", "float", {})
    tw = g.sub(t, g.mul(g.floor(g.mul(t, 1 / 200)), 200.0))  # time wrapped to 0..200 s, so the hashes stay precise
    fres = g.fresnel()
    rim = g.mul(fres, fres)
    x, y, z = g.sep3(g.position("object"))
    # Scan lines, about 60 over the 0.9 tall figure, creeping up: crisp, a lit two thirds and a dark third each.
    band = frac(g, g.sub(g.mul(y, 66.0), g.mul(t, 0.4)))
    line = g.mul(g.smoothstep(band, 0.0, 0.06), g.sub(1.0, g.smoothstep(band, 0.62, 0.68)))
    scan = g.add(0.3, g.mul(line, 0.7))
    # Flicker in steps (12 a second), uneven, with a rare deep drop-out.
    step = g.floor(g.mul(tw, 12.0))
    flick = g.add(0.8, g.mul(hash1(g, step), 0.2))
    drop = g.smoothstep(hash1(g, g.add(step, 7.13)), 0.955, 0.965)
    flick = g.mul(flick, g.sub(1.0, g.mul(drop, 0.65)))
    # Slices that tear dark for a moment: 14 bands across the body, re-rolled 5 times a second.
    slice_ = g.floor(g.mul(y, 14.0))
    tear = g.smoothstep(hash1(g, g.add(g.mul(slice_, 3.71), g.floor(g.mul(tw, 5.0)))), 0.9, 0.915)
    # A bright interference band rolling down the figure every 3 s or so: a sharp edge and a soft tail.
    r = frac(g, g.add(g.mul(y, 0.75), g.mul(t, 0.33)))
    roll = g.mul(g.smoothstep(r, 0.0, 0.04), g.sub(1.0, g.smoothstep(r, 0.04, 0.2)))
    # Grain, re-drawn 24 times a second.
    seed = g.add(g.add(g.add(g.mul(x, 131.0), g.mul(y, 173.0)), g.mul(z, 97.0)), g.mul(g.floor(g.mul(tw, 24.0)), 1.37))
    grain = g.add(0.8, g.mul(hash1(g, seed), 0.4))
    # Solid-ish fill with a brighter rim, as a projected figure reads.
    body = g.add(0.2, g.mul(rim, 1.1))
    amount = g.mul(g.mul(g.mul(g.mul(body, scan), flick), grain), g.sub(1.0, g.mul(tear, 0.75)))
    amount = g.add(amount, g.mul(g.mul(roll, 0.32), flick))
    k = g.mul(amount, g.p("Gain"))
    # The rim and the rolling band go whiter, as overexposed light does.
    white = g.mul(g.mul(g.add(g.mul(rim, 0.14), g.mul(roll, 0.12)), flick), g.p("Gain"))
    color = g.color_add(g.color_scale(g.p("Color"), k), g.node("ND_combine3_color3", "color3", {
        "in1": ("float", white), "in2": ("float", white), "in3": ("float", white)}))
    jitter(g)
    return additive(g, color)


def jitter(g):
    """The vertex stage: the slices that tear (same slices, same hash as the colour's tear) also slip sideways for that
    instant, by up to 1.5 cm, and now and then the whole figure jolts. The offset is in metres (root space), along x.
    Its own time and position nodes, so the vertex stage shares nothing with the pixel stage."""
    t = g.node("ND_time_float", "float", {})
    tw = g.sub(t, g.mul(g.floor(g.mul(t, 1 / 200)), 200.0))
    _, y, _ = g.sep3(g.position("object"))
    seed = g.add(g.mul(g.floor(g.mul(y, 14.0)), 3.71), g.floor(g.mul(tw, 5.0)))
    on = g.smoothstep(hash1(g, seed), 0.9, 0.915)
    side = g.sub(hash1(g, g.add(seed, 5.17)), 0.5)
    step = g.floor(g.mul(tw, 12.0))
    jolt = g.mul(g.smoothstep(hash1(g, g.add(step, 19.7)), 0.975, 0.98), 0.006)
    dx = g.add(g.mul(g.mul(on, side), 0.03), jolt)
    g.vertex = g.node("ND_geometrymodifier_vertexshader", "vertexshader", {
        "modelPositionOffset": ("vector3", g.vec3(dx, 0.0, 0.0))}, name="Vertex")


def beam():
    """The projector's light: a cone rising from an emitter under the figure's feet (scene/Exhibit.kt builds it with uv:
    u around, v from the emitter, 0, to the far end, 1; the emitter disc runs v 0 at its centre to 1 at its rim).
    Bright at the emitter and gone by the far end; rays round the cone that flicker one by one; pulses of light running
    outward; the figure's own stepped flicker (the same hash on the same clock, so the two flicker together). Gain as
    the figure's."""
    g = Graph("Beam", {"Gain": ("float", 0.3), "Color": ("color3", HOLO_BLUE)})
    t = g.node("ND_time_float", "float", {})
    tw = g.sub(t, g.mul(g.floor(g.mul(t, 1 / 200)), 200.0))
    u, v = g.uv(0)
    fall = g.sub(1.0, v)
    fall = g.mul(g.mul(fall, fall), g.sub(1.0, g.smoothstep(v, 0.75, 1.0)))
    ray = g.floor(g.mul(u, 40.0))
    across = frac(g, g.mul(u, 40.0))
    thin = g.mul(g.smoothstep(across, 0.3, 0.5), g.sub(1.0, g.smoothstep(across, 0.5, 0.7)))
    rays = g.mul(thin, g.smoothstep(hash1(g, g.add(g.mul(ray, 1.93), g.floor(g.mul(tw, 7.0)))), 0.45, 0.9))
    pulse = frac(g, g.sub(g.mul(v, 5.0), g.mul(t, 1.4)))
    pulse = g.mul(g.smoothstep(pulse, 0.0, 0.08), g.sub(1.0, g.smoothstep(pulse, 0.08, 0.5)))
    step = g.floor(g.mul(tw, 12.0))
    flick = g.add(0.8, g.mul(hash1(g, step), 0.2))
    drop = g.smoothstep(hash1(g, g.add(step, 7.13)), 0.955, 0.965)
    flick = g.mul(flick, g.sub(1.0, g.mul(drop, 0.65)))
    amount = g.add(g.add(0.1, g.mul(rays, 0.55)), g.mul(pulse, 0.18))
    k = g.mul(g.mul(g.mul(amount, fall), flick), g.p("Gain"))
    white = g.mul(g.mul(g.mul(fall, fall), 0.12), g.mul(flick, g.p("Gain")))
    color = g.color_add(g.color_scale(g.p("Color"), k), g.node("ND_combine3_color3", "color3", {
        "in1": ("float", white), "in2": ("float", white), "in3": ("float", white)}))
    return additive(g, color)


def wrapped_time(g):
    t = g.node("ND_time_float", "float", {})
    return t, g.sub(t, g.mul(g.floor(g.mul(t, 1 / 200)), 200.0))


def facing(g):
    """1 face on, 0 at the silhouette (the complement of graph.fresnel)."""
    return g.sub(1.0, g.fresnel())


def alpha_blend(g, color, opacity, culling="NONE"):
    """Alpha-blended unlit light. Not additive: kusama-pico found ADD draws nothing over bare passthrough (the
    compositor reads alpha), and Jones's rooms are often the real room."""
    g.node("ND__unlit_surfaceshader", "surfaceshader", {"color": ("color3", color), "opacity": ("float", g.clamp(opacity))}, name="Surface")
    g.blending, g.depth_write, g.culling = "TRANSPARENT", 0, culling
    return g


def white3(g, k):
    return g.node("ND_combine3_color3", "color3", {"in1": ("float", k), "in2": ("float", k), "in3": ("float", k)})


def orb():
    """A charged node of chapter 6's network as a solid glass ball with light inside, like a plasma globe: dark tinted
    glass (opaque PBR, polished, a clear coat, so the room's light and the environment streak across it), a glowing
    core seen through the face of the ball and faint filaments that writhe inside it. Charge (0..1) is a hand coming
    near: the core swells and the filaments brighten. Core is the light's colour, Gain its strength (a Color3 does not
    pass 1, so strength goes in Gain); Glass the tint of the glass and Rough its roughness (gold balls are metal)."""
    g = Graph("Orb", {"Core": ("color3", (0.85, 0.3, 1.0)), "Gain": ("float", 1.0), "Charge": ("float", 0.0),
                      "Glass": ("color3", (0.02, 0.012, 0.03)), "Rough": ("float", 0.06), "Metal": ("float", 0.0)})
    _, tw = wrapped_time(g)
    f = facing(g)
    f2 = g.mul(f, f)
    f4 = g.mul(f2, f2)
    core = f4                                          # f^4: a bright core deep in the ball
    n = g.normalize(g.node("ND_normal_vector3", "vector3", {"space": ("string", "object")}))
    nx, ny, nz = g.sep3(n)
    # Two warped sine fields over the ball's own directions; their zero lines are the filaments.
    a = g.sin(g.add(g.add(g.mul(nx, 7.0), g.mul(g.sin(g.add(g.mul(ny, 6.0), g.mul(tw, 1.3))), 1.6)), g.mul(tw, 0.9)))
    b = g.sin(g.sub(g.add(g.mul(nz, 8.0), g.mul(g.sin(g.sub(g.mul(nx, 5.0), g.mul(tw, 1.1))), 1.8)), g.mul(tw, 0.7)))
    la = g.sub(1.0, g.smoothstep(g.absf(a), 0.0, 0.11))
    lb = g.sub(1.0, g.smoothstep(g.absf(b), 0.0, 0.11))
    fil = g.mul(g.maxf(la, lb), f2)
    ch = g.p("Charge")
    amount = g.add(g.mul(core, g.add(0.8, g.mul(ch, 1.2))), g.mul(fil, g.add(0.3, g.mul(ch, 1.1))))
    amount = g.mul(amount, g.p("Gain"))
    hot = g.mul(g.mul(g.mul(core, core), g.add(0.15, ch)), g.mul(g.p("Gain"), 0.5))
    emissive = g.color_add(g.color_scale(g.p("Core"), amount), white3(g, hot))
    g.node("ND__pbr_surfaceshader", "surfaceshader", {
        "baseColor": ("color3", g.p("Glass")), "emissiveColor": ("color3", emissive),
        "roughness": ("float", g.p("Rough")), "metallic": ("float", g.p("Metal")), "specular": ("float", 1.0),
        "clearcoat": ("float", 1.0), "clearcoatRoughness": ("float", 0.03)}, name="Surface")
    g.blending, g.depth_write, g.culling = "OPAQUE", 1, "BACK"
    return g


def halo():
    """The glow round a light, since PICO has no bloom: worn by a sphere shell a few times the size of the light,
    brightest where it is seen through its middle and gone at its silhouette, with a whiter centre. Color, Gain."""
    g = Graph("Halo", {"Color": ("color3", (0.85, 0.3, 1.0)), "Gain": ("float", 0.35), "Inner": ("float", 0.45)})
    f = facing(g)
    f2 = g.mul(f, f)
    soft = g.mul(f2, f)                                # f^3: a soft disc
    # Inner: the light's radius over the shell's. The shell's front would lay its glow over the light itself and
    # turn a dark glass ball milky, so the glow is cut out where the ball stands in front of it: a point of the shell
    # with facing f is seen sqrt(1 - f^2) of the shell's radius from its centre.
    seen = g.sqrt(g.clamp(g.sub(1.0, f2)))
    ring = g.smoothstep(seen, g.mul(g.p("Inner"), 0.92), g.mul(g.p("Inner"), 1.08))
    color = g.p("Color")
    return alpha_blend(g, color, g.mul(g.mul(soft, ring), g.p("Gain")), culling="BACK")


def tube():
    """A line of light (links, traces, filaments) on strips whose uv runs u along in metres and v across, 0 to 1
    (MeshBuilder.strip): a hot white core, a soft coloured glow to the edges, and pulses of current running along.
    Color, Gain; Pulse the pulses' strength (0 none), Density pulses per metre, Speed in metres a second."""
    g = Graph("Tube", {"Color": ("color3", (0.75, 0.25, 0.95)), "Gain": ("float", 1.0), "Pulse": ("float", 0.0),
                       "Density": ("float", 2.0), "Speed": ("float", 0.6)})
    t, _ = wrapped_time(g)
    u, v = g.uv(0)
    a = g.sub(1.0, g.absf(g.sub(g.mul(v, 2.0), 1.0)))   # 0 at the edges, 1 down the middle
    glow = g.mul(a, a)
    core = g.smoothstep(a, 0.72, 0.96)
    p = frac(g, g.sub(g.mul(u, g.p("Density")), g.mul(t, g.mul(g.p("Speed"), g.p("Density")))))
    pulse = g.mul(g.mul(g.smoothstep(p, 0.0, 0.03), g.sub(1.0, g.smoothstep(p, 0.03, 0.3))), g.p("Pulse"))
    opacity = g.mul(g.mul(g.add(g.mul(glow, 0.5), core), g.add(1.0, g.mul(pulse, 1.5))), g.p("Gain"))
    whiten = g.clamp(g.add(g.mul(core, 0.75), g.mul(pulse, 0.4)))
    color = g.color_add(g.color_scale(g.p("Color"), g.sub(1.0, whiten)), white3(g, whiten))
    return alpha_blend(g, color, opacity)


def pool():
    """A pool of light a lit thing throws on the floor or a wall, drawn because the room cannot receive the light:
    on a quad with uv 0..1, brightest in the middle and falling off softly to the round edge, with a faint ring of
    light slowly widening through it. Color, Gain."""
    g = Graph("Pool", {"Color": ("color3", (0.75, 0.25, 0.95)), "Gain": ("float", 0.5)})
    _, tw = wrapped_time(g)
    u, v = g.uv(0)
    x = g.sub(g.mul(u, 2.0), 1.0); y = g.sub(g.mul(v, 2.0), 1.0)
    d2 = g.add(g.mul(x, x), g.mul(y, y))                    # 0 in the middle, 1 at the round edge
    f = g.clamp(g.sub(1.0, d2))
    soft = g.mul(g.mul(f, f), f)
    ring_at = frac(g, g.mul(tw, 0.25))                      # a ring crossing outward every 4 s
    ring = g.mul(g.sub(1.0, g.smoothstep(g.absf(g.sub(d2, ring_at)), 0.0, 0.05)), g.mul(f, 0.35))
    opacity = g.mul(g.add(soft, ring), g.p("Gain"))
    color = g.color_add(g.color_scale(g.p("Color"), g.sub(1.0, g.mul(soft, 0.3))), white3(g, g.mul(soft, 0.3)))
    return alpha_blend(g, color, opacity)


def shade():
    """A soft contact shadow under a card or a letter lying near a surface: on a quad with uv 0..1, dark in the middle
    and fading to nothing at the round edge (scale the quad to make it oval). Color (near black), Gain (its darkness)."""
    g = Graph("Shade", {"Color": ("color3", (0.0, 0.0, 0.0)), "Gain": ("float", 0.5)})
    u, v = g.uv(0)
    x = g.sub(g.mul(u, 2.0), 1.0); y = g.sub(g.mul(v, 2.0), 1.0)
    d2 = g.add(g.mul(x, x), g.mul(y, y))
    f = g.clamp(g.sub(1.0, d2))
    return alpha_blend(g, g.p("Color"), g.mul(g.mul(f, f), g.p("Gain")))


def slab():
    """A card of the new design language: a slab of frosted glass with its text as light inside it (the cards of every
    sorting game, the answers, the letters). Opaque PBR: a dark tinted body, rough (the frost: the room's reflection is
    blurred across it), under a polished clear coat (a sharp reflection on top), so it reads as frosted glass in the
    real room. The text is a texture parameter (coloured on black, painted by TextPlate) shown as emissive light,
    sampled at uv0 shifted by UOff, VOff (TextPlate's pages: a card's state is another page of the same layout). uv1 is the point's place on the face in metres from its centre; HW and HH
    are the face's half sizes, so the edge is lit as a fine line of light round the face and on the sides (whose uv1 is
    set at the corner). Gain: the text's strength; Edge and EdgeGain the edge light; Hot (0..1) a
    carried or wanted card (the edge brightens and the face glows faintly); Glass the body's tint; Rough the frost."""
    g = Graph("Slab", {"Text": ("filename", os.path.join(PROJECT, "Sources", "Textures", "slab_default.png").replace("\\", "/")),
                       "Gain": ("float", 1.0), "UOff": ("float", 0.0), "VOff": ("float", 0.0),
                       "Edge": ("color3", (0.45, 0.95, 1.0)), "EdgeGain": ("float", 1.0), "Hot": ("float", 0.0),
                       "Glass": ("color3", (0.035, 0.07, 0.09)), "Rough": ("float", 0.34),
                       "HW": ("float", 0.08), "HH": ("float", 0.05)})
    u, v = g.uv(0)
    st = g.node("ND_combine2_vector2", "vector2", {"in1": ("float", g.add(u, g.p("UOff"))), "in2": ("float", g.add(v, g.p("VOff")))})
    t = g.image3(g.p("Text"), st)
    tx, ty, tz = g.sep3(t)
    gain = g.p("Gain")
    text = g.node("ND_combine3_color3", "color3", {"in1": ("float", g.mul(tx, gain)), "in2": ("float", g.mul(ty, gain)), "in3": ("float", g.mul(tz, gain))})
    x, y = g.uv(1)
    d = g.minf(g.sub(g.p("HW"), g.absf(x)), g.sub(g.p("HH"), g.absf(y)))   # metres to the nearest edge
    line = g.sub(1.0, g.smoothstep(d, 0.0015, 0.0045))                      # the lit edge
    inner = g.sub(1.0, g.smoothstep(d, 0.0, 0.03))                          # a soft glow inside the edge
    hot = g.p("Hot")
    edge = g.mul(g.add(g.mul(line, g.add(0.55, g.mul(hot, 1.6))), g.mul(inner, g.add(0.04, g.mul(hot, 0.22)))), g.p("EdgeGain"))
    f = facing(g)
    rim = g.mul(g.sub(1.0, f), 0.12)                                         # a faint fresnel sheen at grazing angles
    emissive = g.color_add(text, g.color_scale(g.p("Edge"), g.add(edge, rim)))
    g.node("ND__pbr_surfaceshader", "surfaceshader", {
        "baseColor": ("color3", g.p("Glass")), "emissiveColor": ("color3", emissive),
        "roughness": ("float", g.p("Rough")), "metallic": ("float", 0.0), "specular": ("float", 0.7),
        "clearcoat": ("float", 1.0), "clearcoatRoughness": ("float", 0.04)}, name="Surface")
    g.blending, g.depth_write, g.culling = "OPAQUE", 1, "BACK"
    return g


def main():
    graphs = [hologram(), beam(), orb(), halo(), tube(), pool(), shade(), slab()]
    os.makedirs(SCENES, exist_ok=True)
    os.makedirs(os.path.join(PROJECT, "Sources", "Textures"), exist_ok=True)
    write_black_png(os.path.join(PROJECT, "Sources", "Textures", "slab_default.png"))
    with open(os.path.join(PROJECT, "AgentJonesShaders.spatialproject"), "w", newline="\n") as f:
        f.write('{\n    "projectName": "AgentJonesShaders",\n    "version": "6.1.7"\n}\n')
    keep = {g.name.lower() + ".usda" for g in graphs}
    for old in os.listdir(SCENES):
        if old.endswith(".usda") and old not in keep:
            os.remove(os.path.join(SCENES, old))
            print(f"removed {old}")
    for i, g in enumerate(graphs):
        path = os.path.join(SCENES, g.name.lower() + ".usda")
        with open(path, "w", newline="\n") as f:
            f.write(g.emit(f"5a9e0c3b-71d2-4f08-9b6a-2c41a7e0de{i + 1:02x}"))
        print(f"wrote {path} ({len(g.nodes)} nodes, {g.blending})")


if __name__ == "__main__":
    main()
