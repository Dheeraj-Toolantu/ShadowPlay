using UnityEngine;

namespace GlassBreaker
{
    /// <summary>
    /// Sky dome with a gradient, sun or planet, stars and a 360° skyline (city towers, temple
    /// mountains, ice peaks). It follows the camera so it is always at the horizon. Also sets
    /// fog, ambient light, the sun and weather (snow in the Frozen Zone) for the world.
    /// </summary>
    public class Sky : MonoBehaviour
    {
        public Transform follow;
        GameObject dome, glow;
        ParticleSystem snow;
        static readonly MB m = new MB(), g = new MB();
        System.Random rnd;
        float R() => (float)rnd.NextDouble();
        float R(float a, float b) => a + (b - a) * R();

        const float Dist = 380f;

        public void Apply(WorldDef w, Light sun)
        {
            if (dome) { Destroy(dome.GetComponent<MeshFilter>().sharedMesh); Destroy(dome); }
            if (glow) { Destroy(glow.GetComponent<MeshFilter>().sharedMesh); Destroy(glow); }
            rnd = new System.Random(Catalog.IndexOf(w) * 97 + 5);
            m.Clear(); g.Clear();
            Dome(w);
            Celestial(w);
            Skyline(w);
            dome = m.Spawn("Sky dome", transform, Mats.Sky);
            var skyGlowMat = new Material(Shader.Find("GlassBreaker/SkyGlow") ?? Mats.Additive.shader) { name = "GB SkyGlow" };
            glow = g.Spawn("Sky glow", transform, skyGlowMat);
            dome.GetComponent<MeshFilter>().sharedMesh.bounds = new Bounds(Vector3.zero, Vector3.one * 2000f);
            glow.GetComponent<MeshFilter>().sharedMesh.bounds = new Bounds(Vector3.zero, Vector3.one * 2000f);

            RenderSettings.fog = true;
            RenderSettings.fogMode = FogMode.Linear;
            RenderSettings.fogColor = w.fog;
            RenderSettings.fogStartDistance = w.fogStart;
            RenderSettings.fogEndDistance = w.fogEnd;
            RenderSettings.ambientMode = UnityEngine.Rendering.AmbientMode.Trilight;
            RenderSettings.ambientSkyColor = Color.Lerp(w.skyMid, Color.white, 0.35f);
            RenderSettings.ambientEquatorColor = Color.Lerp(w.fog, Color.white, 0.15f);
            RenderSettings.ambientGroundColor = MB.Shade(w.road, 0.7f);
            if (sun) { sun.color = w.sun; sun.intensity = 1.15f; }
            Mats.SetRim(Color.Lerp(w.skyLow, w.neonB, 0.35f), 0.45f);

            if (snow) Destroy(snow.gameObject);
            if (w.scenery == Scenery.Frozen) snow = MakeSnow();
        }

        void LateUpdate()
        {
            if (!follow) return;
            var p = follow.position;
            transform.position = new Vector3(p.x, 0f, p.z);
        }

        static Vector3 Dir(float yawDeg, float elevDeg)
        {
            float y = yawDeg * Mathf.Deg2Rad, e = elevDeg * Mathf.Deg2Rad;
            return new Vector3(Mathf.Sin(y) * Mathf.Cos(e), Mathf.Sin(e), Mathf.Cos(y) * Mathf.Cos(e));
        }

        static Color SkyAt(WorldDef w, float elev)
        {
            if (elev < 0) return Color.Lerp(w.fog, MB.Shade(w.fog, 0.75f), Mathf.Clamp01(-elev / 25f));
            if (elev < 4) return Color.Lerp(w.fog, w.skyLow, elev / 4f);
            if (elev < 22) return Color.Lerp(w.skyLow, w.skyMid, (elev - 4) / 18f);
            return Color.Lerp(w.skyMid, w.skyTop, Mathf.Clamp01((elev - 22) / 50f));
        }

        void Dome(WorldDef w)
        {
            float[] el = { -40, -4, 0, 2, 5, 9, 14, 20, 28, 38, 52, 70, 90 };
            int seg = 32;
            for (int j = 0; j < el.Length - 1; j++)
                for (int i = 0; i < seg; i++)
                {
                    float y0 = 360f * i / seg, y1 = 360f * (i + 1) / seg;
                    Color c0 = SkyAt(w, el[j]), c1 = SkyAt(w, el[j + 1]);
                    m.QuadC(Dir(y0, el[j]) * Dist, Dir(y0, el[j + 1]) * Dist, Dir(y1, el[j + 1]) * Dist, Dir(y1, el[j]) * Dist, c0, c1, c1, c0);
                }
        }

        void Celestial(WorldDef w)
        {
            bool dark = w.scenery == Scenery.Space || w.scenery == Scenery.Bridge || w.scenery == Scenery.Temple;
            if (dark)
            {
                int n = w.scenery == Scenery.Space ? 420 : 160;
                float minEl = w.scenery == Scenery.Space ? 3f : 24f;
                for (int i = 0; i < n; i++)
                {
                    var d = Dir(R(0, 360f), R(minEl, 88f)) * (Dist - 5f);
                    float s = R(0.35f, 1.1f);
                    var right = Vector3.Cross(d, Vector3.up).normalized * s;
                    var up = Vector3.Cross(right, d).normalized * s;
                    m.Face(d, right, up, Color.Lerp(w.skyTop, Color.white, R(0.4f, 1f)));
                }
            }
            switch (w.scenery)
            {
                case Scenery.Space:
                {
                    // ringed planet and a small moon
                    var c = Dir(18f, 20f) * (Dist - 20f);
                    Basis(c, out var r, out var u);
                    m.Fan(c, r * 70f, u * 70f, 40, Catalog.C(0xFFB07A), Catalog.C(0x6A2A6A));
                    m.Fan(c + (r * 18f + u * 14f) * 0.4f + c.normalized * -1f, r * 35f, u * 35f, 30, MB.Shade(Catalog.C(0xFFE0B0), 1f), Catalog.C(0xFFB07A));
                    var ringC = Color.Lerp(Catalog.C(0xFFD8A0), Color.white, 0.3f); ringC.a = 0.55f;
                    g.Face(c - c.normalized * 2f, r * 150f, (u * 0.25f + r * 0.08f) * 150f * 0.4f, ringC, true);
                    var neb = w.neonB; neb.a = 0.35f;
                    g.Face(Dir(-40f, 35f) * (Dist - 30f), Vector3.right * 160f, Vector3.up * 70f, neb, true);
                    var neb2 = Catalog.C(0xFF3DD8); neb2.a = 0.25f;
                    g.Face(Dir(60f, 50f) * (Dist - 30f), Vector3.right * 130f, Vector3.up * 90f, neb2, true);
                    var mc = Dir(-30f, 12f) * (Dist - 25f);
                    Basis(mc, out var mr, out var mu);
                    m.Fan(mc, mr * 12f, mu * 12f, 20, Catalog.C(0xC8D0E8), Catalog.C(0x5A6480));
                    break;
                }
                case Scenery.Bridge:
                {
                    var c = Dir(-12f, 26f) * (Dist - 20f);
                    Basis(c, out var r, out var u);
                    m.Fan(c, r * 26f, u * 26f, 32, Catalog.C(0xFFE8FF), Catalog.C(0xFF9AF0));
                    var h = Catalog.C(0xFF7AE0); h.a = 0.6f;
                    g.Face(c - c.normalized, r * 110f, u * 110f, h, true);
                    break;
                }
                default:
                {
                    // setting sun straight ahead, with a big warm halo
                    float el = w.scenery == Scenery.Frozen ? 16f : 6f;
                    var c = Dir(4f, el) * (Dist - 20f);
                    Basis(c, out var r, out var u);
                    float size = w.scenery == Scenery.Frozen ? 22f : 34f;
                    m.Fan(c, r * size, u * size, 36, Color.Lerp(w.sun, Color.white, 0.65f), Color.Lerp(w.sun, w.skyLow, 0.3f));
                    var h = w.sun; h.a = 0.75f;
                    g.Face(c - c.normalized, r * size * 5f, u * size * 3.2f, h, true);
                    var h2 = Color.Lerp(w.skyLow, Color.white, 0.2f); h2.a = 0.35f;
                    g.Face(Dir(0f, 2f) * (Dist - 30f), Vector3.right * 420f, Vector3.up * 60f, h2, true);
                    break;
                }
            }
        }

        static void Basis(Vector3 toward, out Vector3 right, out Vector3 up)
        {
            right = Vector3.Cross(Vector3.up, toward).normalized;
            up = Vector3.Cross(toward, right).normalized;
        }

        void Skyline(WorldDef w)
        {
            float dist = Dist - 40f;
            switch (w.scenery)
            {
                case Scenery.City:
                case Scenery.Bridge:
                    Towers(w, dist, w.scenery == Scenery.Bridge ? 1.4f : 1f);
                    Towers(w, dist - 30f, 0.8f);
                    break;
                case Scenery.Temple:
                    Mountains(w, dist, Color.Lerp(Catalog.C(0x2A1A2A), w.fog, 0.45f), 40f, 85f, null);
                    Mountains(w, dist - 40f, Color.Lerp(Catalog.C(0x1E2A1E), w.fog, 0.35f), 20f, 45f, null);
                    break;
                case Scenery.Frozen:
                    Mountains(w, dist, Color.Lerp(Catalog.C(0x6A8AB8), w.fog, 0.35f), 45f, 110f, Color.white);
                    Mountains(w, dist - 40f, Color.Lerp(Catalog.C(0x8AA8D0), w.fog, 0.25f), 20f, 55f, Catalog.C(0xF2F7FF));
                    break;
            }
        }

        void Towers(WorldDef w, float dist, float hMul)
        {
            Color body = Color.Lerp(MB.Shade(w.skyTop, 1.2f), w.fog, 0.45f);
            float yaw = 0;
            while (yaw < 360f)
            {
                float wdeg = R(1.6f, 4f);
                float h = R(18f, 70f) * hMul * (R() < 0.12f ? 1.8f : 1f);
                Color c = MB.Shade(body, R(0.85f, 1.1f));
                Vector3 a = Dir(yaw, 0) * dist, b = Dir(yaw + wdeg, 0) * dist;
                Vector3 up = Vector3.up * h, down = Vector3.down * 30f;
                m.Quad(a + down, a + up, b + up, b + down, c);
                // window dots
                int cols = Mathf.Max(1, (int)(wdeg * 1.6f));
                for (int k = 0; k < cols * (int)(h / 9f); k++)
                {
                    if (R() > 0.45f) continue;
                    float fx = R(0.1f, 0.9f), fy = R(0.05f, 0.92f);
                    Vector3 p = Vector3.Lerp(a, b, fx) + Vector3.up * (h * fy) - Dir(yaw, 0) * 0.5f;
                    Vector3 rr = (b - a).normalized * 0.7f, uu = Vector3.up * 0.9f;
                    m.Face(p, rr, uu, Color.Lerp(R() < 0.5f ? w.neonA : Catalog.C(0xFFD27A), w.fog, 0.3f));
                }
                if (R() < 0.15f)
                {
                    Vector3 top = Vector3.Lerp(a, b, 0.5f) + Vector3.up * (h + 2f) - Dir(yaw, 0) * 0.5f;
                    var col = Catalog.C(0xFF2A3A); col.a = 0.8f;
                    g.Face(top, (b - a).normalized * 4f, Vector3.up * 4f, col, true);
                }
                yaw += wdeg + R(0f, 0.6f);
            }
        }

        void Mountains(WorldDef w, float dist, Color body, float hMin, float hMax, Color? cap)
        {
            float yaw = 0;
            while (yaw < 360f)
            {
                float wdeg = R(8f, 18f), h = R(hMin, hMax), peak = R(0.35f, 0.65f);
                Vector3 a = Dir(yaw, 0) * dist + Vector3.down * 30f, b = Dir(yaw + wdeg, 0) * dist + Vector3.down * 30f;
                Vector3 top = Vector3.Lerp(Dir(yaw, 0), Dir(yaw + wdeg, 0), peak).normalized * dist + Vector3.up * h;
                Color shade = MB.Shade(body, 0.85f);
                m.QuadC(a, top, top, Vector3.Lerp(a, b, peak), body, Color.Lerp(body, w.skyLow, 0.15f), body, body);
                m.QuadC(Vector3.Lerp(a, b, peak), top, top, b, shade, shade, shade, shade);
                if (cap.HasValue)
                {
                    float k = 0.25f;
                    Vector3 l = Vector3.Lerp(top, a + Vector3.up * 30f, k), r = Vector3.Lerp(top, b + Vector3.up * 30f, k);
                    Vector3 mid = Vector3.Lerp(top, Vector3.Lerp(a, b, peak) + Vector3.up * 30f, k * 0.8f);
                    m.Tri(l + (-top.normalized) * 0.5f, top - top.normalized * 0.5f, mid - top.normalized * 0.5f, cap.Value);
                    m.Tri(mid - top.normalized * 0.5f, top - top.normalized * 0.5f, r - top.normalized * 0.5f, MB.Shade(cap.Value, 0.85f));
                }
                yaw += wdeg * R(0.55f, 0.85f);
            }
        }

        ParticleSystem MakeSnow()
        {
            var go = new GameObject("Snow");
            go.transform.SetParent(follow ? follow : transform, false);
            go.transform.localPosition = new Vector3(0, 6f, 14f);
            var ps = go.AddComponent<ParticleSystem>();
            ps.Stop(true, ParticleSystemStopBehavior.StopEmittingAndClear);
            var main = ps.main;
            main.startLifetime = 3.5f;
            main.startSpeed = 0f;
            main.startSize = new ParticleSystem.MinMaxCurve(0.06f, 0.16f);
            main.startColor = new Color(1, 1, 1, 0.85f);
            main.maxParticles = 600;
            main.simulationSpace = ParticleSystemSimulationSpace.World;
            main.gravityModifier = 0.08f;
            var em = ps.emission; em.rateOverTime = 150f;
            var sh = ps.shape; sh.shapeType = ParticleSystemShapeType.Box; sh.scale = new Vector3(26f, 1f, 34f);
            var vel = ps.velocityOverLifetime; vel.enabled = true;
            vel.space = ParticleSystemSimulationSpace.World;
            vel.x = new ParticleSystem.MinMaxCurve(-0.6f, 0.6f);
            vel.y = new ParticleSystem.MinMaxCurve(-2.2f, -1.2f);
            vel.z = new ParticleSystem.MinMaxCurve(-0.4f, 0.4f);
            var rend = go.GetComponent<ParticleSystemRenderer>();
            rend.sharedMaterial = Mats.Additive;
            ps.Play();
            return ps;
        }
    }
}
