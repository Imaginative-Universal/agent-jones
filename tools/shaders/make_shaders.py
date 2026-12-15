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


def main():
    graphs = [hologram(), beam()]
    os.makedirs(SCENES, exist_ok=True)
    os.makedirs(os.path.join(PROJECT, "Sources", "Textures"), exist_ok=True)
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
