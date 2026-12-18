using System.Collections.Generic;
using UnityEngine;

namespace GlassBreaker
{
    /// <summary>Cached procedural meshes for obstacles and pickups. Origin = ground centre, front faces -z (towards the runner).</summary>
    public static class Props
    {
        static readonly Dictionary<string, Mesh> cache = new Dictionary<string, Mesh>();
        static readonly MB mb = new MB();
        static readonly Color White = new Color(0.94f, 0.95f, 0.98f), Black = new Color(0.05f, 0.05f, 0.07f), Chrome = new Color(0.78f, 0.8f, 0.86f);
        static readonly Color Tyre = new Color(0.07f, 0.07f, 0.08f), Glass = new Color(0.1f, 0.16f, 0.26f);
        static readonly Color Amber = new Color(1f, 0.62f, 0.15f), Head = new Color(1f, 0.96f, 0.82f), Tail = new Color(1f, 0.12f, 0.12f);

        static Mesh Get(string key, System.Action build)
        {
            if (cache.TryGetValue(key, out var m) && m != null) return m;
            mb.Clear(); build(); m = mb.ToMesh(key); cache[key] = m; return m;
        }

        public static void ClearCache() { cache.Clear(); }

        // ------------------------------------------------------------------ red delivery truck (6 m, blocks a lane)
        public static readonly Color[] CabColors = { Catalog.C(0xE8222E), Catalog.C(0xE8222E), Catalog.C(0x1F6FE0), Catalog.C(0xFF8A1A) };

        public static Mesh Truck(int variant) => Get("truck" + variant, () =>
        {
            Color cab = CabColors[variant % CabColors.Length], cabD = MB.Shade(cab, 0.62f);
            Color box = variant % 2 == 0 ? White : Catalog.C(0xD9DDE6), boxD = MB.Shade(box, 0.75f);
            // cargo box
            mb.BoxMinMax(new Vector3(-1.15f, 0.75f, -1.2f), new Vector3(1.15f, 3.55f, 3f), box, MB.Shade(box, 0.9f));
            mb.BoxMinMax(new Vector3(-1.17f, 0.75f, -1.25f), new Vector3(1.17f, 0.95f, 3.02f), boxD);
            foreach (int s in new[] { -1, 1 })
            {
                float x = s * 1.162f;
                mb.Face(new Vector3(x, 2.15f, 0.9f), new Vector3(0, 0, s * 2.0f), new Vector3(0, 0.16f, 0), cab);              // livery stripe
                mb.Face(new Vector3(x, 1.85f, 0.9f), new Vector3(0, 0, s * 2.0f), new Vector3(0, 0.05f, 0), MB.Glow(cab, 0.25f));
                mb.Face(new Vector3(x, 2.7f, 1.6f), new Vector3(0, 0, s * 0.8f), new Vector3(0, 0.32f, 0), MB.Shade(cab, 0.9f)); // logo block
            }
            mb.BoxMinMax(new Vector3(-1.1f, 0.35f, -1.2f), new Vector3(1.1f, 0.78f, 3f), Black);                                // chassis
            // cab
            mb.BoxMinMax(new Vector3(-1.1f, 0.45f, -3f), new Vector3(1.1f, 1.55f, -1.2f), cab);
            mb.Push(new Vector3(0, 1.55f, -2.35f), Quaternion.Euler(-14f, 0, 0));
            mb.BoxMinMax(new Vector3(-1.08f, 0, -0.62f), new Vector3(1.08f, 1.3f, 1.15f), cab, cabD);
            mb.Face(new Vector3(0, 0.68f, -0.63f), new Vector3(0.98f, 0, 0), new Vector3(0, 0.5f, 0), Glass);               // windscreen
            mb.Face(new Vector3(-0.45f, 0.82f, -0.635f), new Vector3(0.08f, 0, 0), new Vector3(0, 0.34f, 0), MB.Glow(new Color(0.6f, 0.75f, 1f), 0.35f));
            mb.Face(new Vector3(-0.25f, 0.82f, -0.635f), new Vector3(0.03f, 0, 0), new Vector3(0, 0.34f, 0), MB.Glow(new Color(0.6f, 0.75f, 1f), 0.25f));
            foreach (int s in new[] { -1, 1 })
                mb.Face(new Vector3(s * 1.085f, 0.78f, 0.1f), new Vector3(0, 0, s * 0.55f), new Vector3(0, 0.35f, 0), Glass);  // side windows
            mb.Box(new Vector3(0, 1.36f, -0.35f), new Vector3(1.5f, 0.12f, 0.2f), Black);                                       // roof light bar
            for (int i = -2; i <= 2; i++) mb.Box(new Vector3(i * 0.28f, 1.36f, -0.46f), new Vector3(0.18f, 0.08f, 0.02f), MB.Glow(Amber, 0.9f));
            mb.Pop();
            // deflector over the cab
            mb.Push(new Vector3(0, 2.85f, -1.45f), Quaternion.Euler(-35f, 0, 0));
            mb.Box(new Vector3(0, 0.25f, 0), new Vector3(2.1f, 0.6f, 0.08f), cabD);
            mb.Pop();
            // grille, badge, headlights, bumper, plate
            mb.Face(new Vector3(0, 1.0f, -3.01f), new Vector3(0.62f, 0, 0), new Vector3(0, 0.36f, 0), Black);
            for (int i = 0; i < 5; i++) mb.Box(new Vector3(0, 0.72f + i * 0.14f, -3.03f), new Vector3(1.2f, 0.04f, 0.03f), Chrome);
            mb.Box(new Vector3(0, 1.42f, -3.04f), new Vector3(0.24f, 0.12f, 0.03f), Chrome);
            foreach (int s in new[] { -1, 1 })
            {
                mb.Box(new Vector3(s * 0.86f, 0.98f, -3.02f), new Vector3(0.36f, 0.24f, 0.04f), Chrome);
                mb.Box(new Vector3(s * 0.86f, 0.98f, -3.045f), new Vector3(0.3f, 0.18f, 0.02f), MB.Glow(Head, 1f));
                mb.Box(new Vector3(s * 0.86f, 0.78f, -3.04f), new Vector3(0.28f, 0.06f, 0.02f), MB.Glow(Amber, 0.9f));
                mb.Box(new Vector3(s * 1.2f, 1.9f, -2.3f), new Vector3(0.06f, 0.5f, 0.06f), Black);                              // mirror arm
                mb.Box(new Vector3(s * 1.28f, 1.85f, -2.32f), new Vector3(0.1f, 0.42f, 0.2f), Black);
            }
            mb.BoxMinMax(new Vector3(-1.18f, 0.3f, -3.22f), new Vector3(1.18f, 0.62f, -2.95f), MB.Shade(Chrome, 0.7f));
            mb.Box(new Vector3(0, 0.46f, -3.235f), new Vector3(0.5f, 0.16f, 0.02f), Catalog.C(0xF2D23A));
            // rear doors + tail lights
            mb.Face(new Vector3(0, 2.15f, 3.01f), new Vector3(-0.02f, 0, 0), new Vector3(0, 1.35f, 0), boxD);
            foreach (int s in new[] { -1, 1 }) mb.Box(new Vector3(s * 0.95f, 0.6f, 3.02f), new Vector3(0.22f, 0.12f, 0.03f), MB.Glow(Tail, 0.9f));
            // wheels
            foreach (float z in new[] { -2.25f, 0.9f, 2.2f })
                foreach (int s in new[] { -1, 1 })
                {
                    mb.CylX(new Vector3(s * 1.0f, 0.5f, z), 0.5f, 0.42f, 14, Tyre, Tyre);
                    mb.CylX(new Vector3(s * 1.215f, 0.5f, z), 0.26f, 0.02f, 10, Chrome, Chrome);
                }
        });

        // ------------------------------------------------------------------ parked car (jumpable, 1.1 m)
        public static readonly Color[] CarColors = { Catalog.C(0x2B7BFF), Catalog.C(0xFFC531), Catalog.C(0x2BE38A), Catalog.C(0xF2F2F2), Catalog.C(0xB03AFF) };

        public static Mesh Car(int variant) => Get("car" + variant, () =>
        {
            Color body = CarColors[variant % CarColors.Length], bd = MB.Shade(body, 0.7f);
            mb.BoxMinMax(new Vector3(-0.95f, 0.25f, -1.9f), new Vector3(0.95f, 0.78f, 1.9f), body, MB.Shade(body, 1.05f));
            mb.BoxMinMax(new Vector3(-0.97f, 0.25f, -1.92f), new Vector3(0.97f, 0.4f, 1.92f), bd);
            // cabin
            mb.Push(new Vector3(0, 0.78f, 0.15f));
            mb.Quad(new Vector3(-0.85f, 0, -0.95f), new Vector3(-0.72f, 0.42f, -0.45f), new Vector3(0.72f, 0.42f, -0.45f), new Vector3(0.85f, 0, -0.95f), Glass);
            mb.Quad(new Vector3(0.85f, 0, 1.0f), new Vector3(0.72f, 0.42f, 0.6f), new Vector3(-0.72f, 0.42f, 0.6f), new Vector3(-0.85f, 0, 1.0f), Glass);
            mb.Quad(new Vector3(-0.72f, 0.42f, -0.45f), new Vector3(-0.72f, 0.42f, 0.6f), new Vector3(0.72f, 0.42f, 0.6f), new Vector3(0.72f, 0.42f, -0.45f), body);
            mb.Quad(new Vector3(0.85f, 0, -0.95f), new Vector3(0.72f, 0.42f, -0.45f), new Vector3(0.72f, 0.42f, 0.6f), new Vector3(0.85f, 0, 1.0f), Glass);
            mb.Quad(new Vector3(-0.85f, 0, 1.0f), new Vector3(-0.72f, 0.42f, 0.6f), new Vector3(-0.72f, 0.42f, -0.45f), new Vector3(-0.85f, 0, -0.95f), Glass);
            mb.Pop();
            foreach (int s in new[] { -1, 1 })
            {
                mb.Box(new Vector3(s * 0.66f, 0.62f, -1.91f), new Vector3(0.36f, 0.12f, 0.03f), MB.Glow(Head, 1f));
                mb.Box(new Vector3(s * 0.66f, 0.62f, 1.91f), new Vector3(0.42f, 0.12f, 0.03f), MB.Glow(Tail, 1f));
                foreach (float z in new[] { -1.2f, 1.2f }) mb.CylX(new Vector3(s * 0.86f, 0.33f, z), 0.33f, 0.28f, 12, Tyre, MB.Shade(Chrome, 0.8f));
            }
            mb.Box(new Vector3(0, 0.52f, -1.93f), new Vector3(0.8f, 0.14f, 0.02f), Black);
        });

        // ------------------------------------------------------------------ barricade (jump)
        public static Mesh Barrier() => Get("barrier", () =>
        {
            Color red = Catalog.C(0xE8222E);
            foreach (int s in new[] { -1, 1 })
            {
                mb.Push(new Vector3(s * 0.9f, 0, 0));
                mb.Quad(new Vector3(-0.12f, 0, -0.35f), new Vector3(-0.03f, 0.95f, -0.05f), new Vector3(0.03f, 0.95f, -0.05f), new Vector3(0.12f, 0, -0.35f), MB.Shade(White, 0.8f));
                mb.Quad(new Vector3(0.12f, 0, 0.35f), new Vector3(0.03f, 0.95f, 0.05f), new Vector3(-0.03f, 0.95f, 0.05f), new Vector3(-0.12f, 0, 0.35f), MB.Shade(White, 0.7f));
                mb.Box(new Vector3(0, 0.06f, 0), new Vector3(0.3f, 0.12f, 0.8f), Black);
                mb.Pop();
                mb.Sphere(new Vector3(s * 0.9f, 1.07f, 0), 0.09f, 8, MB.Glow(Amber, 1f));
            }
            for (int b = 0; b < 2; b++)
            {
                float y = 0.48f + b * 0.36f;
                for (int i = 0; i < 8; i++)
                {
                    float x0 = -1.05f + i * 0.2625f;
                    mb.BoxMinMax(new Vector3(x0, y - 0.12f, -0.06f), new Vector3(x0 + 0.2625f, y + 0.12f, 0.06f), i % 2 == 0 ? red : White);
                }
            }
        });

        // ------------------------------------------------------------------ overhead gantry (slide)
        public static Mesh Beam() => Get("beam", () =>
        {
            Color yel = Catalog.C(0xFFC531), steel = Catalog.C(0x4A4F60);
            foreach (int s in new[] { -1, 1 })
            {
                mb.BoxMinMax(new Vector3(s * 1.2f - 0.1f, 0, -0.12f), new Vector3(s * 1.2f + 0.1f, 3.5f, 0.12f), steel);
                mb.Box(new Vector3(s * 1.2f, 0.05f, 0), new Vector3(0.4f, 0.1f, 0.4f), Black);
            }
            for (int i = 0; i < 10; i++)
            {
                float x0 = -1.25f + i * 0.25f;
                mb.BoxMinMax(new Vector3(x0, 1.15f, -0.2f), new Vector3(x0 + 0.25f, 1.75f, 0.2f), i % 2 == 0 ? yel : Black);
            }
            mb.BoxMinMax(new Vector3(-1.3f, 1.75f, -0.15f), new Vector3(1.3f, 3.4f, 0.15f), steel);
            // glowing SLIDE chevrons pointing down
            for (int i = -1; i <= 1; i++)
            {
                Vector3 c = new Vector3(i * 0.7f, 2.55f, -0.16f);
                mb.Quad(c + new Vector3(0, -0.12f, 0), c + new Vector3(0, 0.05f, 0), c + new Vector3(0.18f, 0.35f, 0), c + new Vector3(0.3f, 0.35f, 0), MB.Glow(Tail, 1f));
                mb.Quad(c + new Vector3(-0.3f, 0.35f, 0), c + new Vector3(-0.18f, 0.35f, 0), c + new Vector3(0, 0.05f, 0), c + new Vector3(0, -0.12f, 0), MB.Glow(Tail, 1f));
            }
            for (int i = -2; i <= 2; i++) mb.Sphere(new Vector3(i * 0.5f, 1.1f, -0.2f), 0.05f, 6, MB.Glow(Amber, 1f));
        });

        // ------------------------------------------------------------------ glass pane frame (the pane itself is a separate quad)
        public static Mesh GlassFrame(GlassType t, Color glow) => Get("gframe" + t + glow, () =>
        {
            Color metal = t == GlassType.Armoured ? Catalog.C(0x6A4A2A) : Catalog.C(0x5A6078);
            float hw = t == GlassType.Boss ? 3.7f : 1.15f, h = t == GlassType.Boss ? 4.2f : 3.1f;
            foreach (int s in new[] { -1, 1 })
            {
                mb.BoxMinMax(new Vector3(s * hw - 0.09f, 0, -0.09f), new Vector3(s * hw + 0.09f, h + 0.1f, 0.09f), metal);
                mb.Box(new Vector3(s * hw, h + 0.15f, 0), new Vector3(0.24f, 0.1f, 0.24f), MB.Glow(glow, 0.8f));
            }
            mb.BoxMinMax(new Vector3(-hw - 0.1f, 0, -0.12f), new Vector3(hw + 0.1f, 0.12f, 0.12f), metal);
            mb.BoxMinMax(new Vector3(-hw, 0.12f, -0.13f), new Vector3(hw, 0.16f, -0.1f), MB.Glow(glow, 1f));
            if (t == GlassType.Reinforced || t == GlassType.Armoured || t == GlassType.Boss)
            {
                int bars = t == GlassType.Boss ? 3 : 2;
                for (int i = 1; i <= bars; i++)
                {
                    float y = h * i / (bars + 1);
                    mb.BoxMinMax(new Vector3(-hw, y - 0.05f, -0.06f), new Vector3(hw, y + 0.05f, 0.06f), metal);
                    for (int b = -1; b <= 1; b += 2) mb.Sphere(new Vector3(b * hw * 0.6f, y, -0.07f), 0.05f, 6, Chrome);
                }
            }
            if (t == GlassType.Boss) mb.BoxMinMax(new Vector3(-hw - 0.1f, h, -0.12f), new Vector3(hw + 0.1f, h + 0.18f, 0.12f), MB.Glow(glow, 0.6f));
        });

        public static Mesh GlassPane(GlassType t) => Get("gpane" + (t == GlassType.Boss), () =>
        {
            float hw = t == GlassType.Boss ? 3.6f : 1.06f, h = t == GlassType.Boss ? 4.15f : 3.05f;
            mb.Quad(new Vector3(-hw, 0.16f, 0), new Vector3(-hw, h, 0), new Vector3(hw, h, 0), new Vector3(hw, 0.16f, 0), Color.white, true);
        });

        // ------------------------------------------------------------------ pickups
        public static Mesh Coin() => Get("coin", () =>
        {
            Color gold = Catalog.C(0xFFC531), dark = Catalog.C(0xC98A00);
            mb.Push(Vector3.zero, Quaternion.Euler(90, 0, 0));
            mb.Frustum(new Vector3(0, -0.06f, 0), 0.38f, 0.38f, 0.12f, 18, MB.Glow(gold, 0.06f), true, MB.Glow(gold, 0.1f));
            mb.Frustum(new Vector3(0, -0.075f, 0), 0.27f, 0.27f, 0.15f, 14, dark, true, MB.Glow(Catalog.C(0xFFD24A), 0.25f));
            mb.Pop();
        });

        public static Mesh Magnet() => Get("magnet", () =>
        {
            Color red = Catalog.C(0xFF2A3A);
            for (int i = 0; i <= 8; i++)
            {
                float a = Mathf.PI * i / 8f;
                mb.Box(new Vector3(Mathf.Cos(a) * 0.32f, -Mathf.Sin(a) * 0.32f, 0), new Vector3(0.16f, 0.16f, 0.16f), MB.Glow(red, 0.3f));
            }
            foreach (int s in new[] { -1, 1 })
            {
                mb.Box(new Vector3(s * 0.32f, 0.12f, 0), new Vector3(0.17f, 0.24f, 0.17f), MB.Glow(red, 0.3f));
                mb.Box(new Vector3(s * 0.32f, 0.3f, 0), new Vector3(0.18f, 0.12f, 0.18f), MB.Glow(White, 0.5f));
            }
        });

        public static Mesh Shield() => Get("shield", () =>
        {
            Color cy = Catalog.C(0x29E6FF);
            Vector3[] pts = { new Vector3(-0.34f, 0.32f, 0), new Vector3(0.34f, 0.32f, 0), new Vector3(0.3f, -0.1f, 0), new Vector3(0, -0.4f, 0), new Vector3(-0.3f, -0.1f, 0) };
            for (int i = 0; i < 5; i++)
            {
                var a = pts[i]; var b = pts[(i + 1) % 5];
                mb.Tri(Vector3.back * 0.06f, a + Vector3.back * 0.06f, b + Vector3.back * 0.06f, MB.Glow(cy, 0.4f));
                mb.Tri(Vector3.forward * 0.06f, b + Vector3.forward * 0.06f, a + Vector3.forward * 0.06f, MB.Glow(cy, 0.4f));
            }
            mb.Box(new Vector3(0, 0.02f, -0.07f), new Vector3(0.08f, 0.4f, 0.02f), MB.Glow(White, 0.8f));
            mb.Box(new Vector3(0, 0.08f, -0.07f), new Vector3(0.36f, 0.08f, 0.02f), MB.Glow(White, 0.8f));
        });

        public static Mesh Ball() => Get("ball", () =>
        {
            mb.Sphere(Vector3.zero, 0.2f, 12, MB.Glow(new Color(0.85f, 0.95f, 1f), 0.35f));
            mb.Sphere(new Vector3(-0.06f, 0.07f, -0.12f), 0.06f, 6, MB.Glow(White, 1f));
        });

        /// <summary>Flat card using the full uv square, for additive halos (lies in the XY plane).</summary>
        public static Mesh Halo() => Get("halo", () => mb.GlowCard(Vector3.zero, new Vector3(-0.5f, 0, 0), new Vector3(0, 0.5f, 0), Color.white));

        /// <summary>Glass shard (small irregular triangle, both sides).</summary>
        public static Mesh Shard(int v) => Get("shard" + v, () =>
        {
            var r = new System.Random(v * 31 + 7);
            float F() => (float)r.NextDouble();
            Vector3 a = new Vector3(-0.2f - F() * 0.15f, -0.15f - F() * 0.1f, 0), b = new Vector3(F() * 0.1f, 0.2f + F() * 0.2f, 0), c = new Vector3(0.2f + F() * 0.15f, -0.1f - F() * 0.15f, 0);
            mb.Quad(a, b, c, c, Color.white, true);
            mb.Quad(c, b, a, a, Color.white, true);
        });
    }
}
