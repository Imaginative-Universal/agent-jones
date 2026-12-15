#!/usr/bin/env python3
"""Agent Jones's Shader Graph materials, written as Spatial Editor scenes under
tools/shaders/AgentJonesShaders/Sources/Scenes and packed by tools/shaders/pack.ps1 into
app/src/main/assets/agentjonesshaders.bundle. The route and the builder are off-the-page's (graph.py;
D:/Source/Repos/PICO-SHADER-GRAPH.md).

  Hologram  the chapter 5 Vitruvian figure (props/vitruvian.glb), drawn as light. Additive (ADD, no depth write), so
            the dark parts add nothing over the real room:
              - a rim: bright where the surface turns away (fresnel), faint face on, so the body reads as a shell
                of light, solid at its edges;
              - fine scan lines across the body (object y, in model units: the figure is 0.9 tall), drifting up;
              - a brighter sweep that climbs the figure every few seconds;
              - a slight flicker.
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
CYAN = (0.31, 0.85, 1.0)


def additive(g, color):
    g.node("ND__unlit_surfaceshader", "surfaceshader", {"color": ("color3", color), "opacity": ("float", 1.0)}, name="Surface")
    g.blending, g.depth_write = "ADD", 0
    return g


def frac(g, x):
    """x - floor(x): right for negative x too (graph.fract is a modulo, for positive inputs only)."""
    return g.sub(x, g.floor(x))


def hologram():
    g = Graph("Hologram", {"Gain": ("float", 0.12), "Color": ("color3", CYAN)})
    t = g.node("ND_time_float", "float", {})
    fres = g.fresnel()
    rim = g.mul(fres, fres)
    _, y, _ = g.sep3(g.position("object"))
    # Fine lines, about 70 across the figure's height, drifting up slowly.
    lines = g.smoothstep(frac(g, g.sub(g.mul(y, 78.0), g.mul(t, 0.6))), 0.72, 1.0)
    # A sweep climbing the body every 4 s: a sharp leading edge with a soft tail below it.
    s = frac(g, g.sub(g.mul(y, 0.9), g.mul(t, 0.25)))
    sweep = g.mul(g.smoothstep(s, 0.78, 0.97), g.sub(1.0, g.smoothstep(s, 0.97, 1.0)))
    flicker = g.add(0.93, g.mul(g.mul(g.sin(g.mul(t, 41.0)), g.sin(g.mul(t, 7.3))), 0.07))
    amount = g.add(g.add(g.add(0.07, g.mul(rim, 1.15)), g.mul(lines, 0.16)), g.mul(sweep, 0.55))
    k = g.mul(g.mul(amount, flicker), g.p("Gain"))
    # The rim also goes a little whiter, as an emissive edge does.
    white = g.mul(g.mul(rim, 0.35), g.p("Gain"))
    color = g.color_add(g.color_scale(g.p("Color"), k), g.node("ND_combine3_color3", "color3", {
        "in1": ("float", white), "in2": ("float", white), "in3": ("float", white)}))
    return additive(g, color)


def main():
    graphs = [hologram()]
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
