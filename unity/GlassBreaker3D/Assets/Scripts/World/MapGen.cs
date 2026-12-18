using UnityEngine;

namespace GlassBreaker
{
    /// <summary>
    /// Builds 40 m scenery chunks for each world. A chunk is two meshes: <see cref="lit"/> (all
    /// solid geometry, one draw call) and <see cref="glow"/> (additive light halos and reflections).
    /// Chunks join seamlessly so they can be recycled in any order.
    /// </summary>
    public class ChunkMeshes { public Mesh lit, glow; }

    public static class MapGen
    {
        const float L = Tune.ChunkLen;
        const float RW = 3.9f;            // road half-width
        static readonly MB m = new MB(), g = new MB();
        static System.Random rnd;
        static float R() => (float)rnd.NextDouble();
        static float R(float a, float b) => a + (b - a) * R();
        static int Ri(int a, int bExcl) => rnd.Next(a, bExcl);
        static T Pick<T>(T[] arr) => arr[rnd.Next(arr.Length)];
        static readonly int[] Sides = { -1, 1 };

        public static ChunkMeshes Build(WorldDef w, int seed)
        {
            rnd = new System.Random(seed * 7919 + Catalog.IndexOf(w) * 131 + 3);
            m.Clear(); g.Clear();
            switch (w.scenery)
            {
                case Scenery.City: City(w); break;
                case Scenery.Temple: Temple(w); break;
                case Scenery.Frozen: Frozen(w); break;
                case Scenery.Space: Space(w); break;
                case Scenery.Bridge: Bridge(w); break;
            }
            return new ChunkMeshes { lit = m.ToMesh(w.id + " chunk " + seed), glow = g.ToMesh(w.id + " glow " + seed) };
        }

        // ================================================================== shared pieces
        /// <summary>Horizontal rectangle facing up.</summary>
        static void Flat(float x0, float x1, float z0, float z1, float y, Color c)
            => m.Face(new Vector3((x0 + x1) * 0.5f, y, (z0 + z1) * 0.5f), new Vector3((x1 - x0) * 0.5f, 0, 0), new Vector3(0, 0, (z1 - z0) * 0.5f), c);

        /// <summary>Additive halo card facing the runner.</summary>
        static void Halo(Vector3 p, float size, Color c, float alpha)
        {
            c.a = alpha;
            g.GlowCard(p, new Vector3(-size, 0, 0), new Vector3(0, size, 0), c);
        }

        /// <summary>Additive streak lying on the road: a wet-asphalt reflection.</summary>
        static void Reflection(float x, float z, float halfLen, float halfW, Color c, float alpha)
        {
            c.a = alpha;
            g.Face(new Vector3(x, 0.02f, z), new Vector3(halfW, 0, 0), new Vector3(0, 0, halfLen), c, true);
        }

        static void Road(WorldDef w, Color baseCol, bool dashes = true, float shade = 0.06f)
        {
            for (int i = 0; i < 10; i++)
            {
                float z0 = i * 4f;
                Color c = MB.Shade(baseCol, 1f - shade + R() * shade * 2f);
                Flat(-RW, RW, z0, z0 + 4f, 0f, c);
            }
            // darker wet patches
            for (int i = 0; i < 3; i++)
            {
                float x = R(-3f, 3f), z = R(2f, L - 4f);
                Flat(x - R(0.4f, 1f), x + R(0.4f, 1f), z, z + R(1.5f, 3.5f), 0.004f, MB.Shade(baseCol, 0.72f));
            }
            Color edge = new Color(0.92f, 0.92f, 0.95f);
            foreach (int s in Sides) Flat(s * 3.72f - 0.07f, s * 3.72f + 0.07f, 0, L, 0.008f, edge);
            if (dashes)
                for (float z = 1f; z < L; z += 6f)
                    foreach (int s in Sides) Flat(s * 1.2f - 0.07f, s * 1.2f + 0.07f, z, z + 3f, 0.008f, MB.Glow(w.line, 0.35f));
        }

        static void Sidewalk(float x0, float x1, Color top, Color curb)
        {
            foreach (int s in Sides)
            {
                float a = s * x0, b = s * x1;
                m.BoxMinMax(new Vector3(Mathf.Min(a, b), 0, 0), new Vector3(Mathf.Max(a, b), 0.2f, L), curb, top);
                for (float z = 0; z < L; z += 2f) Flat(Mathf.Min(a, b) + 0.3f, Mathf.Max(a, b) - 0.02f, z + 0.03f, z + 1.97f, 0.202f, MB.Shade(top, 0.94f + R() * 0.1f));
            }
        }

        static void StreetLamp(int s, float z, Color light, float armTo = 2.7f)
        {
            Color pole = new Color(0.16f, 0.17f, 0.22f);
            float x = s * (RW + 0.55f);
            m.Cyl(new Vector3(x, 0.2f, z), 0.09f, 6.6f, 8, pole);
            m.Box(new Vector3(x, 0.45f, z), new Vector3(0.32f, 0.5f, 0.32f), pole);
            float ax = s * armTo;
            m.BoxMinMax(new Vector3(Mathf.Min(x, ax), 6.65f, z - 0.06f), new Vector3(Mathf.Max(x, ax), 6.8f, z + 0.06f), pole);
            m.Box(new Vector3(ax, 6.62f, z), new Vector3(0.7f, 0.16f, 0.36f), pole);
            m.Box(new Vector3(ax, 6.52f, z), new Vector3(0.6f, 0.05f, 0.28f), MB.Glow(light, 1f));
            Halo(new Vector3(ax, 6.45f, z), 1.6f, light, 0.55f);
            Halo(new Vector3(ax, 6.45f, z), 0.5f, Color.white, 0.6f);
            Reflection(ax, z + 2.5f, 3.5f, 0.55f, light, 0.22f);
        }

        static void Tree(Vector3 p, float scale, Color leaf, Color trunk)
        {
            m.Frustum(p, 0.16f * scale, 0.11f * scale, 2.2f * scale, 7, trunk, false);
            Color l2 = MB.Shade(leaf, 1.25f), l3 = MB.Shade(leaf, 0.8f);
            m.Sphere(p + new Vector3(0, 2.9f, 0) * scale, new Vector3(1.4f, 1.15f, 1.4f) * scale, 9, leaf, 5);
            m.Sphere(p + new Vector3(0.55f, 3.5f, -0.2f) * scale, new Vector3(0.95f, 0.85f, 0.95f) * scale, 8, l2, 4);
            m.Sphere(p + new Vector3(-0.6f, 3.3f, 0.3f) * scale, new Vector3(0.9f, 0.8f, 0.9f) * scale, 8, l3, 4);
        }

        static void Pine(Vector3 p, float scale, Color leaf, Color snow)
        {
            m.Cyl(p, 0.18f * scale, 1.2f * scale, 6, new Color(0.3f, 0.2f, 0.15f), false);
            for (int i = 0; i < 4; i++)
            {
                float y = (0.9f + i * 1.05f) * scale, r = (1.7f - i * 0.35f) * scale;
                m.Frustum(p + Vector3.up * y, r, 0f, 1.7f * scale, 8, leaf, true, MB.Shade(leaf, 0.7f));
                m.Frustum(p + Vector3.up * (y + 0.95f * scale), r * 0.42f, 0f, 0.75f * scale, 8, snow, false);
            }
        }

        // ================================================================== NEON CITY
        static readonly Color[] CityWalls = { Catalog.C(0x2A2340), Catalog.C(0x3A2A4A), Catalog.C(0x24304A), Catalog.C(0x48304A), Catalog.C(0x1E2A3A), Catalog.C(0x5A3A3A) };
        static readonly Color[] WindowLit = { Catalog.C(0xFFD27A), Catalog.C(0xFFE6A8), Catalog.C(0x9AE8FF), Catalog.C(0xFFB06A) };

        static void City(WorldDef w)
        {
            Road(w, w.road);
            Sidewalk(RW, 8.5f, Catalog.C(0x6A5A72), Catalog.C(0xB8A8C0));
            foreach (int s in Sides)
            {
                // street furniture
                StreetLamp(s, s < 0 ? 8f : 28f, Catalog.C(0xFFC27A));
                for (float z = R(3f, 7f); z < L - 2f; z += R(11f, 15f)) Tree(new Vector3(s * 6.4f, 0.2f, z), R(0.85f, 1.1f), Catalog.C(0x2E5A3A), Catalog.C(0x4A3426));
                // railing at the kerb
                Color rail = Catalog.C(0x8A8FA8);
                for (float z = 0; z < L; z += 2.5f)
                    m.Box(new Vector3(s * 4.2f, 0.65f, z), new Vector3(0.06f, 0.9f, 0.06f), rail);
                m.BoxMinMax(new Vector3(s * 4.2f - 0.04f, 1.05f, 0), new Vector3(s * 4.2f + 0.04f, 1.12f, L), rail);
                m.BoxMinMax(new Vector3(s * 4.2f - 0.03f, 0.7f, 0), new Vector3(s * 4.2f + 0.03f, 0.75f, L), rail);
                // buildings
                float z0 = R(-1f, 1f);
                while (z0 < L)
                {
                    float wd = R(7f, 12f), dp = R(8f, 14f), h = R(12f, 46f);
                    float z1 = Mathf.Min(z0 + wd, L + 0.5f);
                    Building(w, s, 8.6f, dp, z0, z1, h);
                    z0 = z1 + R(0.6f, 2.5f);
                }
            }
        }

        static void Building(WorldDef w, int s, float xIn, float depth, float z0, float z1, float h)
        {
            Color wall = Color.Lerp(Pick(CityWalls), w.skyLow, 0.12f);
            float xa = s * xIn, xb = s * (xIn + depth);
            m.BoxMinMax(new Vector3(Mathf.Min(xa, xb), 0, z0), new Vector3(Mathf.Max(xa, xb), h, z1), wall, MB.Shade(wall, 0.8f));
            // ground-floor shop front
            Color shop = R() < 0.5f ? w.neonA : w.neonB;
            float fx = xa - s * 0.03f;
            m.Face(new Vector3(fx, 1.6f, (z0 + z1) * 0.5f), new Vector3(0, 0, -s * (z1 - z0) * 0.42f), new Vector3(0, 1.2f, 0), MB.Glow(Color.Lerp(shop, Color.white, 0.3f), 0.35f));
            m.Box(new Vector3(xa - s * 0.35f, 3.05f, (z0 + z1) * 0.5f), new Vector3(0.7f, 0.12f, (z1 - z0) * 0.9f), MB.Glow(shop, 0.85f));
            Reflection(s * 3.2f, (z0 + z1) * 0.5f, (z1 - z0) * 0.35f, 0.5f, shop, 0.12f);
            // windows on the facade facing the road and on the front face
            bool cyan = R() < 0.3f;
            for (float y = 4.2f; y < h - 1.5f; y += 3f)
            {
                for (float z = z0 + 1.2f; z < z1 - 0.8f; z += 2.1f)
                {
                    bool lit = R() < 0.42f;
                    Color c = lit ? MB.Glow(cyan ? WindowLit[2] : Pick(WindowLit), R(0.35f, 0.7f)) : MB.Shade(Catalog.C(0x1A2034), R(0.8f, 1.3f));
                    m.Face(new Vector3(xa - s * 0.02f, y, z + 0.5f), new Vector3(0, 0, -s * 0.5f), new Vector3(0, 0.75f, 0), c);
                }
                for (float x = xIn + 1.2f; x < xIn + depth - 0.8f; x += 2.1f)
                {
                    bool lit = R() < 0.42f;
                    Color c = lit ? MB.Glow(Pick(WindowLit), R(0.35f, 0.65f)) : MB.Shade(Catalog.C(0x1A2034), R(0.8f, 1.3f));
                    m.Face(new Vector3(s * (x + 0.5f), y, z0 - 0.02f), new Vector3(0.5f, 0, 0), new Vector3(0, 0.75f, 0), c);
                }
            }
            // roof details
            m.BoxMinMax(new Vector3(Mathf.Min(xa, xb), h, z0), new Vector3(Mathf.Max(xa, xb), h + 0.5f, z0 + 0.4f), MB.Shade(wall, 1.2f));
            if (R() < 0.6f)
            {
                float ax = s * (xIn + depth * R(0.3f, 0.7f)), az = R(z0 + 1f, z1 - 1f);
                m.Cyl(new Vector3(ax, h, az), 0.06f, R(3f, 7f), 5, Catalog.C(0x50506A), false);
                m.Sphere(new Vector3(ax, h + 7.2f, az), 0.2f, 6, MB.Glow(Catalog.C(0xFF2A3A), 1f));
            }
            if (R() < 0.45f) m.Cyl(new Vector3(s * (xIn + depth * 0.6f), h, R(z0 + 1.5f, z1 - 1.5f)), 1.1f, 2.2f, 10, Catalog.C(0x5A4A40));
            // vertical neon sign hanging off the facade
            if (R() < 0.55f && h > 16f)
            {
                Color neon = R() < 0.5f ? w.neonA : w.neonB;
                float zc = R(z0 + 1f, z1 - 1f), y0 = R(5f, 8f), sh = R(4f, 7f);
                m.Box(new Vector3(xa - s * 0.6f, y0 + sh * 0.5f, zc), new Vector3(1.0f, sh, 0.25f), Catalog.C(0x101018));
                m.Box(new Vector3(xa - s * 0.6f, y0 + sh * 0.5f, zc - 0.14f), new Vector3(0.75f, sh - 0.4f, 0.04f), MB.Glow(neon, 0.6f));
                Halo(new Vector3(xa - s * 0.6f, y0 + sh * 0.5f, zc - 0.3f), sh * 0.7f, neon, 0.35f);
            }
        }

        // ================================================================== ANCIENT TEMPLE
        static void Temple(WorldDef w)
        {
            Color stoneA = Catalog.C(0x8A7460), stoneB = Catalog.C(0x6E5A4A);
            for (int i = 0; i < 20; i++)
                for (int j = -2; j < 2; j++)
                {
                    float z = i * 2f, x = j * 1.95f;
                    Flat(x + 0.03f, x + 1.92f, z + 0.03f, z + 1.97f, 0f, MB.Shade((i + j) % 2 == 0 ? stoneA : stoneB, R(0.9f, 1.08f)));
                }
            Flat(-RW, RW, 0, L, -0.01f, Catalog.C(0x2A2018));
            foreach (int s in Sides) Flat(s * 1.2f - 0.06f, s * 1.2f + 0.06f, 0, L, 0.006f, MB.Glow(w.line, 0.25f));
            Color wall = Catalog.C(0x7A6450), moss = Catalog.C(0x3E6A34);
            foreach (int s in Sides)
            {
                m.BoxMinMax(new Vector3(Mathf.Min(s * 3.95f, s * 4.6f), 0, 0), new Vector3(Mathf.Max(s * 3.95f, s * 4.6f), 1.1f, L), wall, moss);
                for (float z = 0; z < L; z += 10f)
                {
                    float x = s * 4.3f;
                    m.Box(new Vector3(x, 1.2f, z + 0.5f), new Vector3(0.9f, 2.4f, 0.9f), MB.Shade(wall, 1.1f));
                    m.Box(new Vector3(x, 2.5f, z + 0.5f), new Vector3(1.1f, 0.25f, 1.1f), MB.Shade(wall, 0.9f));
                    // lantern
                    m.Box(new Vector3(x, 2.95f, z + 0.5f), new Vector3(0.42f, 0.6f, 0.42f), MB.Glow(Catalog.C(0xFF9A3A), 0.9f));
                    m.Frustum(new Vector3(x, 3.25f, z + 0.5f), 0.4f, 0.05f, 0.35f, 4, Catalog.C(0x3A2A20));
                    Halo(new Vector3(x, 2.95f, z + 0.3f), 1.5f, Catalog.C(0xFFA040), 0.6f);
                    Reflection(s * 3.2f, z + 2f, 2.5f, 0.6f, Catalog.C(0xFFA040), 0.16f);
                }
                // jungle and ruins beyond the wall
                for (float z = R(0f, 4f); z < L; z += R(6f, 10f)) Tree(new Vector3(s * R(6f, 9f), 0, z), R(1.2f, 1.7f), Color.Lerp(Catalog.C(0x2E6A30), Catalog.C(0x5A7A2A), R()), Catalog.C(0x4A3426));
                for (int k = 0; k < 2; k++)
                {
                    float zc = R(4f, L - 4f), xc = s * R(14f, 22f), size = R(7f, 11f);
                    for (int step = 0; step < 5; step++)
                    {
                        float sz = size * (1f - step * 0.18f);
                        m.Box(new Vector3(xc, step * 2.2f + 1.1f, zc), new Vector3(sz, 2.2f, sz), MB.Shade(stoneA, 0.85f + step * 0.04f), MB.Shade(moss, 1.1f));
                    }
                    m.Box(new Vector3(xc, 12.2f, zc), new Vector3(2.2f, 2.2f, 2.2f), MB.Shade(stoneB, 0.9f));
                    m.Box(new Vector3(xc - s * 1.12f, 12f, zc), new Vector3(0.05f, 1.2f, 0.9f), MB.Glow(w.neonB, 0.6f));
                }
                // tall carved columns
                for (float z = 5f; z < L; z += 20f)
                {
                    float x = s * 7.2f;
                    m.Cyl(new Vector3(x, 0, z), 0.8f, 9f, 10, MB.Shade(stoneA, 1.05f));
                    for (float y = 1.5f; y < 9f; y += 2f) m.Cyl(new Vector3(x, y, z), 0.86f, 0.25f, 10, MB.Shade(stoneB, 0.9f));
                    m.Box(new Vector3(x, 9.3f, z), new Vector3(2.2f, 0.6f, 2.2f), stoneB);
                    m.Sphere(new Vector3(x, 10.3f, z), 0.6f, 8, MB.Glow(w.neonB, 0.55f));
                    Halo(new Vector3(x, 10.3f, z - 0.4f), 2.2f, w.neonB, 0.35f);
                }
            }
            // torii-style gate over the road
            if (R() < 0.6f)
            {
                Color red = Catalog.C(0xC0302A);
                float z = 20f;
                foreach (int s in Sides) m.Cyl(new Vector3(s * 4.3f, 0, z), 0.35f, 7.6f, 10, red);
                m.Box(new Vector3(0, 6.6f, z), new Vector3(10f, 0.45f, 0.5f), red);
                m.Box(new Vector3(0, 7.7f, z), new Vector3(11.5f, 0.55f, 0.8f), Catalog.C(0x2A1A18));
                m.Box(new Vector3(0, 7.1f, z), new Vector3(0.6f, 1.0f, 0.3f), MB.Shade(red, 0.8f));
                for (int i = -2; i <= 2; i++) Halo(new Vector3(i * 2f, 6.2f, z - 0.4f), 0.6f, Catalog.C(0xFFB050), 0.5f);
            }
        }

        // ================================================================== FROZEN ZONE
        static void Frozen(WorldDef w)
        {
            Road(w, w.road, true, 0.04f);
            for (int i = 0; i < 6; i++)
            {
                float x = R(-3.4f, 3.4f), z = R(0, L - 3f);
                Flat(x - 0.05f, x + 0.05f, z, z + R(2f, 5f), 0.006f, MB.Glow(Color.white, 0.2f));
            }
            Color snow = Catalog.C(0xF2F7FF), snowS = Catalog.C(0xC8DAF0), leaf = Catalog.C(0x1E4A4A);
            foreach (int s in Sides)
            {
                for (float z = 0; z < L; z += 4f)
                {
                    float h = R(0.4f, 1.3f);
                    m.BoxMinMax(new Vector3(Mathf.Min(s * 3.95f, s * 7.5f), 0, z), new Vector3(Mathf.Max(s * 3.95f, s * 7.5f), h, z + 4f), snowS, snow);
                }
                for (float z = 4f; z < L; z += 20f) StreetLamp(s, z + (s < 0 ? 0f : 10f), Catalog.C(0x9AD8FF));
                for (float z = R(0, 3f); z < L; z += R(3f, 6f)) Pine(new Vector3(s * R(8f, 15f), 0.4f, z), R(1f, 1.8f), leaf, snow);
                Flat(Mathf.Min(s * 7.5f, s * 40f), Mathf.Max(s * 7.5f, s * 40f), 0, L, 0.35f, snow);
                // glowing ice crystals
                for (int k = 0; k < 2; k++)
                {
                    Vector3 p = new Vector3(s * R(5f, 7f), 0.6f, R(2f, L - 2f));
                    Color ice = k == 0 ? w.neonA : w.neonB;
                    for (int c = 0; c < 4; c++)
                    {
                        m.Push(p, Quaternion.Euler(R(-25f, 25f), R(0, 360f), R(-25f, 25f)));
                        m.Frustum(Vector3.zero, R(0.2f, 0.35f), 0f, R(1.2f, 2.6f), 5, MB.Glow(ice, 0.55f), false);
                        m.Pop();
                    }
                    Halo(p + Vector3.up * 1.2f, 2f, ice, 0.4f);
                }
                // ice cliffs
                for (int k = 0; k < 2; k++)
                {
                    float xc = s * R(18f, 30f), zc = R(0f, L);
                    m.Push(new Vector3(xc, 0, zc), Quaternion.Euler(0, R(0, 90f), 0));
                    m.Frustum(Vector3.zero, R(5f, 8f), R(1.5f, 3f), R(10f, 22f), 6, Color.Lerp(snowS, w.neonA, 0.25f), true, snow);
                    m.Pop();
                }
            }
        }

        // ================================================================== SPACE STATION
        static void Space(WorldDef w)
        {
            Color plate = w.road, plateL = MB.Shade(w.road, 1.25f), wall = Catalog.C(0x3A4260), dark = Catalog.C(0x161A28);
            for (int i = 0; i < 10; i++)
                for (int j = -2; j < 2; j++)
                    Flat(j * 1.95f + 0.04f, j * 1.95f + 1.91f, i * 4f + 0.04f, i * 4f + 3.96f, 0f, (i + j) % 2 == 0 ? plate : plateL);
            Flat(-RW, RW, 0, L, -0.01f, dark);
            foreach (int s in Sides)
            {
                Flat(s * 1.2f - 0.05f, s * 1.2f + 0.05f, 0, L, 0.006f, MB.Glow(w.neonB, 0.7f));
                Flat(s * 3.72f - 0.08f, s * 3.72f + 0.08f, 0, L, 0.006f, MB.Glow(w.neonA, 0.85f));
                Reflection(s * 3.72f, L * 0.5f, L * 0.5f, 0.35f, w.neonA, 0.12f);
                // floor gutter and wall
                Flat(Mathf.Min(s * RW, s * 5.6f), Mathf.Max(s * RW, s * 5.6f), 0, L, 0f, dark);
                for (float z = 0; z < L; z += 5f)
                {
                    float xi = s * 5.6f;
                    m.BoxMinMax(new Vector3(Mathf.Min(xi, xi + s * 0.6f), 0, z + 0.1f), new Vector3(Mathf.Max(xi, xi + s * 0.6f), 8f, z + 4.9f), wall, MB.Shade(wall, 0.8f));
                    m.Face(new Vector3(xi - s * 0.01f, 2.4f, z + 2.5f), new Vector3(0, 0, -s * 2.1f), new Vector3(0, 0.08f, 0), MB.Glow(w.neonB, 0.8f));
                    m.Face(new Vector3(xi - s * 0.01f, 5.2f, z + 2.5f), new Vector3(0, 0, -s * 1.9f), new Vector3(0, 1.4f, 0), MB.Shade(dark, 1.4f));
                    if (R() < 0.5f) m.Face(new Vector3(xi - s * 0.02f, 5.2f, z + 2.5f), new Vector3(0, 0, -s * 0.6f), new Vector3(0, 0.45f, 0), MB.Glow(R() < 0.5f ? w.neonA : w.glass, 0.7f));
                    m.CylZ(new Vector3(xi - s * 0.15f, 0.6f, z + 2.5f), 0.14f, 5f, 8, Catalog.C(0x5A6480));
                }
                // outer hull to hide the void at the sides
                m.BoxMinMax(new Vector3(Mathf.Min(s * 6.2f, s * 9f), -2f, 0), new Vector3(Mathf.Max(s * 6.2f, s * 9f), 8.4f, L), dark);
            }
            // ribs: arches across the corridor; the roof is open between them to show space
            for (float z = 0; z < L; z += 10f)
            {
                Color rib = Catalog.C(0x4A5478);
                foreach (int s in Sides) m.BoxMinMax(new Vector3(Mathf.Min(s * 5.4f, s * 6.4f), 0, z), new Vector3(Mathf.Max(s * 5.4f, s * 6.4f), 9f, z + 1f), rib);
                m.BoxMinMax(new Vector3(-6.4f, 8f, z), new Vector3(6.4f, 9f, z + 1f), rib);
                foreach (int s in Sides)
                {
                    Vector3 a = new Vector3(s * 5.4f, 6.5f, z), b = new Vector3(s * 5.4f, 8f, z), c = new Vector3(s * 3.9f, 8f, z);
                    if (s < 0) m.Tri(a, b, c, rib); else m.Tri(a, c, b, rib);
                }
                m.Box(new Vector3(0, 7.94f, z + 0.5f), new Vector3(9f, 0.1f, 0.3f), MB.Glow(w.neonA, 0.9f));
                Halo(new Vector3(0, 7.7f, z - 0.1f), 3.5f, w.neonA, 0.22f);
                Reflection(0, z + 1.5f, 1.5f, 3.2f, w.neonA, 0.1f);
            }
        }

        // ================================================================== CYBER BRIDGE
        static void Bridge(WorldDef w)
        {
            Road(w, w.road);
            Color steel = Catalog.C(0x2A2240), steelL = Catalog.C(0x4A3A6A);
            m.BoxMinMax(new Vector3(-5f, -1.6f, 0), new Vector3(5f, -0.01f, L), steel);
            m.BoxMinMax(new Vector3(-2.5f, -4.5f, 0), new Vector3(2.5f, -1.6f, L), MB.Shade(steel, 0.7f));
            foreach (int s in Sides)
            {
                Flat(Mathf.Min(s * RW, s * 5f), Mathf.Max(s * RW, s * 5f), 0, L, 0f, steelL);
                Flat(s * 3.72f - 0.1f, s * 3.72f + 0.1f, 0, L, 0.01f, MB.Glow(w.neonA, 0.9f));
                Reflection(s * 3f, L * 0.5f, L * 0.5f, 0.5f, w.neonA, 0.14f);
                // railing with neon strip
                for (float z = 0; z < L; z += 2f) m.Box(new Vector3(s * 4.8f, 0.6f, z), new Vector3(0.1f, 1.2f, 0.1f), steelL);
                m.BoxMinMax(new Vector3(s * 4.8f - 0.06f, 1.15f, 0), new Vector3(s * 4.8f + 0.06f, 1.27f, L), MB.Glow(w.neonB, 0.85f));
                m.BoxMinMax(new Vector3(s * 4.8f - 0.05f, 0.6f, 0), new Vector3(s * 4.8f + 0.05f, 0.66f, L), steelL);
                // side truss under the deck
                for (float z = 0; z < L; z += 5f)
                {
                    m.Push(new Vector3(s * 5f, -1.6f, z + 2.5f), Quaternion.Euler(45f, 0, 0));
                    m.Box(Vector3.zero, new Vector3(0.2f, 0.2f, 3.4f), steelL);
                    m.Pop();
                }
            }
            // suspension tower with cables
            float tz = 8f;
            foreach (int s in Sides)
            {
                float x = s * 6.2f;
                m.BoxMinMax(new Vector3(x - 0.7f, -6f, tz - 0.7f), new Vector3(x + 0.7f, 34f, tz + 0.7f), steel);
                m.Face(new Vector3(x - s * 0.71f, 14f, tz), new Vector3(0, 0, -s * 0.12f), new Vector3(0, 20f, 0), MB.Glow(w.neonA, 0.9f));
                m.Face(new Vector3(x, 14f, tz - 0.71f), new Vector3(0.12f, 0, 0), new Vector3(0, 20f, 0), MB.Glow(w.neonB, 0.9f));
                m.Sphere(new Vector3(x, 34.6f, tz), 0.5f, 6, MB.Glow(Catalog.C(0xFF2A3A), 1f));
                Halo(new Vector3(x, 34.6f, tz - 0.5f), 2.5f, Catalog.C(0xFF2A3A), 0.4f);
                // cables fanning back and forward from the top
                for (int k = 1; k <= 4; k++)
                    foreach (int dir in Sides)
                    {
                        Vector3 top = new Vector3(x, 33f - k * 1.2f, tz), bot = new Vector3(s * 4.95f, 1.3f, tz + dir * (4f + k * 3.5f));
                        Vector3 mid = (top + bot) * 0.5f, d = bot - top;
                        m.Push(mid, Quaternion.LookRotation(d));
                        m.Box(Vector3.zero, new Vector3(0.07f, 0.07f, d.magnitude), MB.Glow(Color.Lerp(steelL, w.neonB, 0.5f), 0.3f));
                        m.Pop();
                    }
            }
            m.BoxMinMax(new Vector3(-6.9f, 30f, tz - 0.5f), new Vector3(6.9f, 31.2f, tz + 0.5f), steel);
            m.Box(new Vector3(0, 29.9f, tz - 0.5f), new Vector3(12f, 0.12f, 0.05f), MB.Glow(w.neonB, 1f));
            // floating hologram billboards
            foreach (int s in Sides)
            {
                if (R() < 0.6f) continue;
                Color c = R() < 0.5f ? w.neonA : w.neonB;
                c.a = 0.28f;
                Vector3 p = new Vector3(s * R(12f, 18f), R(8f, 16f), R(10f, 30f));
                float hw = R(3f, 5f), hh = R(1.6f, 2.6f);
                g.Face(p, new Vector3(-hw, 0, 0), new Vector3(0, hh, 0), new Color(c.r, c.g, c.b, 0.1f), false);
                for (int line = 0; line < 4; line++)
                {
                    var lc = c; lc.a = 0.5f;
                    g.Face(p + new Vector3(0, hh * (0.6f - line * 0.4f), -0.01f), new Vector3(-hw * R(0.5f, 0.9f), 0, 0), new Vector3(0, 0.12f, 0), lc, true);
                }
                Halo(p, hw * 1.4f, c, 0.25f);
            }
        }
    }
}
