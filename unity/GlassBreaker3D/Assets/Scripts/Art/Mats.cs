using System.Collections.Generic;
using UnityEngine;

namespace GlassBreaker
{
    /// <summary>Shared materials. The shaders live in Assets/Resources/Shaders so they are always in the build.</summary>
    public static class Mats
    {
        static Material lit, sky, add, glassBase;
        static readonly Dictionary<Color, Material> addTint = new Dictionary<Color, Material>();

        static Shader Find(string name, string fallback)
        {
            var s = Shader.Find(name);
            if (s == null) { Debug.LogWarning("Shader missing: " + name + ", using " + fallback); s = Shader.Find(fallback); }
            return s;
        }

        public static Material Lit
        {
            get
            {
                if (lit == null) { lit = new Material(Find("GlassBreaker/Lit", "Standard")) { name = "GB Lit", enableInstancing = true }; }
                return lit;
            }
        }

        public static Material Sky
        {
            get { if (sky == null) sky = new Material(Find("GlassBreaker/Sky", "Sprites/Default")) { name = "GB Sky" }; return sky; }
        }

        public static Material Additive
        {
            get { if (add == null) add = new Material(Find("GlassBreaker/Additive", "Sprites/Default")) { name = "GB Additive", enableInstancing = true }; return add; }
        }

        public static Material AdditiveTint(Color tint)
        {
            if (!addTint.TryGetValue(tint, out var m))
            {
                m = new Material(Additive) { name = "GB Additive tint" };
                m.SetColor("_Color", tint);
                addTint[tint] = m;
            }
            return m;
        }

        /// <summary>New glass material (each pane owns one so its damage can be animated).</summary>
        public static Material Glass(Color tint, Color edge)
        {
            if (glassBase == null) glassBase = new Material(Find("GlassBreaker/Glass", "Sprites/Default")) { name = "GB Glass" };
            var m = new Material(glassBase);
            m.SetColor("_Color", tint);
            m.SetColor("_Edge", edge);
            m.SetFloat("_Damage", 0f);
            return m;
        }

        static Material shadow;
        /// <summary>Soft round blob shadow (multiplies the ground darker).</summary>
        public static Material Shadow
        {
            get
            {
                if (shadow == null)
                {
                    const int n = 64;
                    var tex = new Texture2D(n, n, TextureFormat.RGBA32, false) { wrapMode = TextureWrapMode.Clamp, name = "blob" };
                    var px = new Color32[n * n];
                    for (int y = 0; y < n; y++)
                        for (int x = 0; x < n; x++)
                        {
                            float dx = (x + 0.5f) / n * 2 - 1, dy = (y + 0.5f) / n * 2 - 1;
                            float a = Mathf.Clamp01(1f - Mathf.Sqrt(dx * dx + dy * dy));
                            px[y * n + x] = new Color32(0, 0, 0, (byte)(a * a * 170));
                        }
                    tex.SetPixels32(px); tex.Apply();
                    shadow = new Material(Find("Sprites/Default", "Unlit/Transparent")) { name = "GB Shadow", mainTexture = tex };
                }
                return shadow;
            }
        }

        public static void SetRim(Color rim, float strength)
        {
            Lit.SetColor("_RimColor", rim);
            Lit.SetFloat("_RimStrength", strength);
        }
    }
}
