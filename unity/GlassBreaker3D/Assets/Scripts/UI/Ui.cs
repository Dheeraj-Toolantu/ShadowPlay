using System.Collections.Generic;
using UnityEngine;

namespace GlassBreaker
{
    /// <summary>
    /// All menus and the HUD, drawn with Unity's immediate-mode GUI on a 1080-wide virtual canvas
    /// (portrait). Rounded panels and gradient buttons use textures generated at start-up.
    /// </summary>
    public class Ui : MonoBehaviour
    {
        public static Ui I;
        Texture2D round, grad, circle, white;
        GUIStyle roundStyle, gradStyle, text;
        Font display;
        float S, W = 1080f, H, top, bottom;
        int browseChar, browseWorld;

        class Pop { public string s; public Vector3 at; public Color c; public float t; }
        readonly List<Pop> pops = new List<Pop>();
        string banner; Color bannerCol; float bannerT = 9f;

        static readonly Color Gold = new Color(1f, 0.77f, 0.19f), Orange = new Color(1f, 0.45f, 0.12f), Blue = new Color(0.16f, 0.55f, 1f);
        static readonly Color Purple = new Color(0.55f, 0.32f, 1f), Ink = new Color(0.04f, 0.03f, 0.1f), Dim = new Color(0.04f, 0.02f, 0.1f, 0.72f);

        void Awake()
        {
            I = this;
            useGUILayout = false;
            display = Resources.Load<Font>("Fonts/Oswald");
            round = MakeRound(96, 30, false);
            grad = MakeRound(96, 34, true);
            circle = MakeRound(64, 32, false);
            white = Texture2D.whiteTexture;
            roundStyle = new GUIStyle { normal = { background = round }, border = new RectOffset(32, 32, 32, 32) };
            gradStyle = new GUIStyle { normal = { background = grad }, border = new RectOffset(36, 36, 36, 36) };
            text = new GUIStyle { font = display, wordWrap = false, clipping = TextClipping.Overflow, richText = false };
        }

        static Texture2D MakeRound(int n, int radius, bool gradient)
        {
            var tex = new Texture2D(n, n, TextureFormat.RGBA32, false) { wrapMode = TextureWrapMode.Clamp, filterMode = FilterMode.Bilinear };
            var px = new Color32[n * n];
            for (int y = 0; y < n; y++)
                for (int x = 0; x < n; x++)
                {
                    float cx = Mathf.Clamp(x + 0.5f, radius, n - radius), cy = Mathf.Clamp(y + 0.5f, radius, n - radius);
                    float d = Vector2.Distance(new Vector2(x + 0.5f, y + 0.5f), new Vector2(cx, cy));
                    float a = Mathf.Clamp01(radius - d + 0.5f);
                    float v = 1f;
                    if (gradient)
                    {
                        float fy = y / (float)(n - 1);                // 0 bottom .. 1 top
                        v = Mathf.Lerp(0.7f, 1f, fy);
                        if (fy > 0.55f && fy < 0.8f) v = Mathf.Min(1f, v + 0.12f);    // gloss band
                        if (d > radius - 4f && fy > 0.5f) v = 1f;                    // bright rim on top
                    }
                    px[y * n + x] = new Color(v, v, v, a);
                }
            tex.SetPixels32(px); tex.Apply();
            return tex;
        }

        // ================================================================== public hooks
        public void Banner(string s, Color c) { banner = s; bannerCol = c; bannerT = 0f; }

        public void Popup(string s, Vector3 world, Color c)
        {
            if (pops.Count > 12) pops.RemoveAt(0);
            pops.Add(new Pop { s = s, at = world, c = c });
        }

        void Update()
        {
            float dt = Time.unscaledDeltaTime;
            bannerT += dt;
            for (int i = pops.Count - 1; i >= 0; i--) { pops[i].t += dt; if (pops[i].t > 0.9f) pops.RemoveAt(i); }
            if (Game.I != null)
            {
                // the pause button must not start swipes
                float s = Screen.width / W;
                Swipe.ignore = new Rect(Screen.width - 170f * s, Screen.height - (top + 170f) * s, 170f * s, 170f * s);
            }
        }

        // ================================================================== drawing helpers
        void Box(Rect r, Color c) { if (Event.current.type != EventType.Repaint) return; var o = GUI.color; GUI.color = c; roundStyle.Draw(r, false, false, false, false); GUI.color = o; }
        void Grad(Rect r, Color c) { if (Event.current.type != EventType.Repaint) return; var o = GUI.color; GUI.color = c; gradStyle.Draw(r, false, false, false, false); GUI.color = o; }
        void Fill(Rect r, Color c) { var o = GUI.color; GUI.color = c; GUI.DrawTexture(r, white); GUI.color = o; }
        void Circle(Rect r, Color c) { var o = GUI.color; GUI.color = c; GUI.DrawTexture(r, circle); GUI.color = o; }

        void Coin(float x, float y, float d)
        {
            Circle(new Rect(x, y, d, d), new Color(0.75f, 0.5f, 0f));
            Circle(new Rect(x + d * 0.06f, y + d * 0.04f, d * 0.88f, d * 0.88f), Gold);
            Circle(new Rect(x + d * 0.24f, y + d * 0.22f, d * 0.52f, d * 0.52f), new Color(1f, 0.88f, 0.45f));
        }

        void Text(Rect r, string s, int size, Color c, TextAnchor a = TextAnchor.MiddleCenter, bool outline = true, bool body = false)
        {
            text.font = body ? null : display;
            text.fontSize = size;
            text.fontStyle = body ? FontStyle.Bold : FontStyle.Normal;
            text.alignment = a;
            text.wordWrap = body;
            if (outline)
            {
                float o = Mathf.Max(2f, size * 0.045f);
                text.normal.textColor = new Color(Ink.r, Ink.g, Ink.b, c.a * 0.9f);
                GUI.Label(new Rect(r.x - o, r.y, r.width, r.height), s, text);
                GUI.Label(new Rect(r.x + o, r.y, r.width, r.height), s, text);
                GUI.Label(new Rect(r.x, r.y - o, r.width, r.height), s, text);
                GUI.Label(new Rect(r.x, r.y + o * 1.6f, r.width, r.height), s, text);
            }
            text.normal.textColor = c;
            GUI.Label(r, s, text);
        }

        bool Button(Rect r, string label, Color c, int size = 64, bool enabled = true)
        {
            bool hover = enabled && r.Contains(Event.current.mousePosition) && (Input.GetMouseButton(0) || Input.touchCount > 0);
            var rr = hover ? new Rect(r.x + 6, r.y + 6, r.width - 12, r.height - 12) : r;
            Box(new Rect(rr.x, rr.y + 10, rr.width, rr.height), new Color(0, 0, 0, 0.45f));
            Grad(rr, enabled ? c : new Color(0.35f, 0.35f, 0.42f));
            Text(rr, label, size, enabled ? Color.white : new Color(0.8f, 0.8f, 0.85f));
            if (enabled && GUI.Button(r, GUIContent.none, GUIStyle.none)) { Sfx.I.Click(); return true; }
            return false;
        }

        void Chip(Rect r, string s, Color tint, bool coin = false)
        {
            Box(r, new Color(0, 0, 0, 0.5f));
            Box(new Rect(r.x + 4, r.y + 4, r.width - 8, r.height - 8), new Color(tint.r * 0.35f, tint.g * 0.35f, tint.b * 0.45f, 0.85f));
            float x = r.x + 18;
            if (coin) { Coin(x, r.y + r.height * 0.2f, r.height * 0.6f); x += r.height * 0.7f; }
            Text(new Rect(x, r.y, r.xMax - x - 14, r.height), s, (int)(r.height * 0.5f), Color.white, coin ? TextAnchor.MiddleCenter : TextAnchor.MiddleCenter, false);
        }

        // ================================================================== frame
        void OnGUI()
        {
            var g = Game.I;
            if (g == null) return;
            S = Screen.width / W;
            H = Screen.height / S;
            var safe = Screen.safeArea;
            top = (Screen.height - safe.yMax) / S;
            bottom = safe.yMin / S;
            GUI.matrix = Matrix4x4.TRS(Vector3.zero, Quaternion.identity, new Vector3(S, S, 1f));
            GUI.depth = 0;

            switch (g.state)
            {
                case State.Home: Home(g); break;
                case State.Runners: Runners(g); break;
                case State.Worlds: Worlds(g); break;
                case State.Playing: Hud(g); break;
                case State.Paused: Hud(g); Paused(g); break;
                case State.Over: Hud(g); Over(g); break;
            }
        }

        // ================================================================== HOME
        void Home(Game g)
        {
            float y0 = top + 28f;
            Chip(new Rect(28, y0, 300, 86), Save.Coins.ToString("N0"), Gold, true);
            Chip(new Rect(W - 328, y0, 300, 86), "BEST " + Save.BestScore.ToString("N0"), Purple);

            float ly = top + 150f;
            var m = GUI.matrix;
            GUIUtility.RotateAroundPivot(-4f, new Vector2(W * 0.5f, ly + 140) * S);
            Text(new Rect(0, ly - 20, W, 190), "GLASS", 190, Color.white);
            Text(new Rect(0, ly + 150, W, 170), "BREAKER", 160, Gold);
            Fill(new Rect(W * 0.5f - 300, ly + 145, 600, 8), new Color(0.4f, 0.95f, 1f, 0.9f));
            GUI.matrix = m;
            Text(new Rect(0, ly + 330, W, 60), "SMASH  ·  DODGE  ·  RUN", 40, new Color(0.75f, 0.95f, 1f));

            float py = H - bottom - 560f;
            Chip(new Rect(W * 0.5f - 190, py - 120, 380, 84), g.chr.name + "  ·  " + g.world.name, g.chr.accent);
            if (Button(new Rect(150, py, 780, 190), "PLAY", Orange, 110)) g.StartRun();
            if (Button(new Rect(60, py + 230, 460, 140), "RUNNERS", Purple, 58))
            { browseChar = Catalog.IndexOf(g.chr); g.state = State.Runners; g.runner.avatar.pose = Pose.Cheer; }
            if (Button(new Rect(W - 520, py + 230, 460, 140), "WORLDS", Blue, 58))
            { browseWorld = Catalog.IndexOf(g.world); g.state = State.Worlds; }
            if (Button(new Rect(W * 0.5f - 160, py + 400, 320, 100), Save.Sound ? "SOUND ON" : "SOUND OFF", new Color(0.25f, 0.25f, 0.4f), 40))
            { Save.Sound = !Save.Sound; Sfx.I.Music(Save.Sound); }
        }

        // ================================================================== RUNNERS
        void Runners(Game g)
        {
            Text(new Rect(0, top + 40, W, 130), "RUNNERS", 110, Color.white);
            Chip(new Rect(W * 0.5f - 160, top + 175, 320, 80), Save.Coins.ToString("N0"), Gold, true);
            var c = Catalog.Characters[browseChar];
            float my = H * 0.42f;
            if (Button(new Rect(24, my, 130, 180), "<", Purple, 90)) { browseChar = (browseChar + Catalog.Characters.Length - 1) % Catalog.Characters.Length; g.PreviewCharacter(Catalog.Characters[browseChar]); }
            if (Button(new Rect(W - 154, my, 130, 180), ">", Purple, 90)) { browseChar = (browseChar + 1) % Catalog.Characters.Length; g.PreviewCharacter(Catalog.Characters[browseChar]); }
            if (g.runner.avatar.Def != c) g.PreviewCharacter(c);

            float py = H - bottom - 620f;
            var panel = new Rect(40, py, W - 80, 600);
            Box(panel, new Color(0, 0, 0, 0.55f));
            Box(new Rect(panel.x + 6, panel.y + 6, panel.width - 12, 14), c.accent);
            Text(new Rect(panel.x, py + 30, panel.width, 120), c.name, 100, c.accent);
            Text(new Rect(panel.x + 60, py + 150, panel.width - 120, 110), c.desc, 38, new Color(0.88f, 0.9f, 1f), TextAnchor.MiddleCenter, false, true);
            bool owned = Save.Owns(c), selected = g.chr == c;
            var br = new Rect(W * 0.5f - 330, py + 290, 660, 150);
            if (owned)
            {
                if (Button(br, selected ? "SELECTED" : "SELECT", selected ? new Color(0.2f, 0.75f, 0.45f) : Orange, 72, !selected)) { g.chr = c; Save.CharId = c.id; }
            }
            else
            {
                bool can = Save.Coins >= c.price;
                if (Button(br, "BUY  " + c.price.ToString("N0"), can ? Gold : Gold, 72, can))
                { Save.Coins -= c.price; Save.Own(c); g.chr = c; Save.CharId = c.id; Sfx.I.Power(); }
                if (!can) Text(new Rect(0, br.yMax + 6, W, 50), "COLLECT MORE COINS ON YOUR RUNS", 34, new Color(1f, 0.8f, 0.5f));
            }
            if (Button(new Rect(W * 0.5f - 200, py + 480, 400, 100), "BACK", new Color(0.3f, 0.3f, 0.45f), 48))
            { g.state = State.Home; g.GoHome(); }
        }

        // ================================================================== WORLDS
        void Worlds(Game g)
        {
            Text(new Rect(0, top + 40, W, 130), "WORLDS", 110, Color.white);
            var w = Catalog.Worlds[browseWorld];
            float my = H * 0.42f;
            int n = Catalog.Worlds.Length;
            if (Button(new Rect(24, my, 130, 180), "<", Blue, 90)) { browseWorld = (browseWorld + n - 1) % n; g.ApplyWorld(Catalog.Worlds[browseWorld]); }
            if (Button(new Rect(W - 154, my, 130, 180), ">", Blue, 90)) { browseWorld = (browseWorld + 1) % n; g.ApplyWorld(Catalog.Worlds[browseWorld]); }

            float py = H - bottom - 620f;
            var panel = new Rect(40, py, W - 80, 600);
            Box(panel, new Color(0, 0, 0, 0.55f));
            Box(new Rect(panel.x + 6, panel.y + 6, panel.width - 12, 14), w.neonB);
            Text(new Rect(panel.x, py + 30, panel.width, 120), w.name, 92, w.neonA);
            Text(new Rect(panel.x + 60, py + 150, panel.width - 120, 110), w.desc, 38, new Color(0.88f, 0.9f, 1f), TextAnchor.MiddleCenter, false, true);
            var br = new Rect(W * 0.5f - 330, py + 290, 660, 150);
            bool unlocked = Save.Unlocked(w), selected = Save.WorldId == w.id || (g.world == w && Catalog.World(Save.WorldId) == w);
            if (unlocked)
            {
                if (Button(br, selected ? "SELECTED" : "SELECT", selected ? new Color(0.2f, 0.75f, 0.45f) : Orange, 72, !selected)) Save.WorldId = w.id;
            }
            else
            {
                Button(br, "LOCKED", Gold, 72, false);
                Text(new Rect(0, br.yMax + 6, W, 50), "RUN " + w.unlockDist.ToString("N0") + " m IN ONE GO TO UNLOCK", 34, new Color(1f, 0.8f, 0.5f));
            }
            if (Button(new Rect(W * 0.5f - 200, py + 480, 400, 100), "BACK", new Color(0.3f, 0.3f, 0.45f), 48))
            {
                var chosen = Catalog.World(Save.WorldId);
                if (!Save.Unlocked(chosen)) chosen = Catalog.Worlds[0];
                if (g.world != chosen) g.ApplyWorld(chosen);
                g.state = State.Home; g.GoHome();
            }
        }

        // ================================================================== HUD
        void Hud(Game g)
        {
            float y = top + 20f;
            var bar = new Rect(20, y, W - 40, 140);
            Box(new Rect(bar.x, bar.y + 8, bar.width, bar.height), new Color(0, 0, 0, 0.35f));
            Box(bar, new Color(0.06f, 0.04f, 0.16f, 0.78f));
            // multiplier
            var mr = new Rect(38, y + 16, 120, 108);
            Grad(mr, g.Mult > 1 ? Gold : new Color(0.45f, 0.45f, 0.6f));
            Text(mr, "x" + g.Mult, 66, Color.white);
            if (g.comboT > 0f) Fill(new Rect(mr.x + 10, mr.yMax - 14, (mr.width - 20) * g.comboT / Tune.ComboWindow, 8), Color.white);
            // score
            Text(new Rect(178, y + 6, 360, 80), Mathf.RoundToInt(g.score).ToString("N0"), 70, Color.white, TextAnchor.MiddleLeft, false);
            Text(new Rect(180, y + 80, 360, 44), "SCORE", 30, new Color(0.7f, 0.75f, 1f), TextAnchor.MiddleLeft, false);
            // coins
            Coin(520, y + 36, 64);
            Text(new Rect(594, y + 20, 160, 100), g.coinsRun.ToString(), 58, Gold, TextAnchor.MiddleLeft, false);
            // distance
            Text(new Rect(700, y + 20, 200, 100), Mathf.FloorToInt(g.dist) + " m", 56, Color.white, TextAnchor.MiddleRight, false);
            // pause
            var pr = new Rect(W - 150, y + 16, 112, 108);
            if (g.state == State.Playing)
            {
                Grad(pr, Blue);
                Fill(new Rect(pr.x + 36, pr.y + 30, 14, 48), Color.white);
                Fill(new Rect(pr.x + 62, pr.y + 30, 14, 48), Color.white);
                if (GUI.Button(pr, GUIContent.none, GUIStyle.none)) { Sfx.I.Click(); g.Pause(true); }
            }
            // power-ups
            float px = 40;
            if (g.shieldT > 0f) { PowerChip(px, y + 160, "SHIELD", g.shieldT / 12f, new Color(0.2f, 0.85f, 1f)); px += 300; }
            if (g.magnetT > 0f) PowerChip(px, y + 160, "MAGNET", g.magnetT / 10f, new Color(1f, 0.3f, 0.35f));

            // floating score pops
            foreach (var p in pops)
            {
                var sp = g.cam.WorldToScreenPoint(p.at);
                if (sp.z <= 0) continue;
                float a = 1f - p.t / 0.9f;
                var c = p.c; c.a = a;
                Text(new Rect(sp.x / S - 150, (Screen.height - sp.y) / S - 60 - p.t * 140, 300, 80), p.s, 56, c);
            }
            // banner
            if (bannerT < 1.5f && banner != null)
            {
                float t = bannerT;
                float sc = t < 0.15f ? Mathf.Lerp(0.6f, 1.1f, t / 0.15f) : Mathf.Lerp(1.1f, 1f, Mathf.Min(1f, (t - 0.15f) / 0.2f));
                float a = t > 1.2f ? 1f - (t - 1.2f) / 0.3f : 1f;
                var c = bannerCol; c.a = a;
                var m = GUI.matrix;
                GUIUtility.ScaleAroundPivot(new Vector2(sc, sc), new Vector2(W * 0.5f, H * 0.3f) * S);
                Text(new Rect(0, H * 0.3f - 60, W, 120), banner, 84, c);
                GUI.matrix = m;
            }
            if (g.state == State.Playing) Tutorial(g);
        }

        void PowerChip(float x, float y, string label, float frac, Color c)
        {
            var r = new Rect(x, y, 280, 66);
            Box(r, new Color(0, 0, 0, 0.55f));
            Box(new Rect(r.x + 6, r.y + 6, (r.width - 12) * Mathf.Clamp01(frac), r.height - 12), new Color(c.r, c.g, c.b, 0.75f));
            Text(r, label, 36, Color.white, TextAnchor.MiddleCenter, false);
        }

        void Tutorial(Game g)
        {
            if (Save.TutorialDone) return;
            string hint = null;
            float nearest = 45f;
            foreach (var o in g.spawner.items)
            {
                if (o.dead) continue;
                float dz = o.z - g.runner.z;
                if (dz < 2f || dz > nearest) continue;
                string h = o.kind switch
                {
                    OKind.Glass => "TAP TO THROW AND SMASH THE GLASS",
                    OKind.Truck => "SWIPE LEFT OR RIGHT TO DODGE",
                    OKind.Barrier => "SWIPE UP TO JUMP",
                    OKind.Car => "SWIPE UP TO JUMP",
                    OKind.Beam => "SWIPE DOWN TO SLIDE",
                    _ => null,
                };
                if (h != null) { hint = h; nearest = dz; }
            }
            if (hint == null) return;
            float pulse = 0.85f + 0.15f * Mathf.Sin(Time.unscaledTime * 8f);
            var r = new Rect(60, H - bottom - 300, W - 120, 130);
            Box(r, new Color(0, 0, 0, 0.6f));
            Text(r, hint, (int)(52 * pulse), Gold);
        }

        // ================================================================== PAUSE / GAME OVER
        void Paused(Game g)
        {
            Fill(new Rect(0, 0, W, H), Dim);
            Text(new Rect(0, H * 0.3f, W, 160), "PAUSED", 140, Color.white);
            if (Button(new Rect(W * 0.5f - 330, H * 0.48f, 660, 160), "RESUME", Orange, 80)) g.Pause(false);
            if (Button(new Rect(W * 0.5f - 330, H * 0.48f + 200, 660, 130), "HOME", new Color(0.3f, 0.3f, 0.45f), 60)) g.GoHome();
        }

        void Over(Game g)
        {
            float a = Mathf.Clamp01((g.overT - 0.7f) / 0.4f);
            if (a <= 0f) return;
            Fill(new Rect(0, 0, W, H), new Color(Dim.r, Dim.g, Dim.b, Dim.a * a));
            float y = H * 0.17f + (1f - a) * 80f;
            var panel = new Rect(50, y, W - 100, 1180);
            Box(panel, new Color(0.07f, 0.05f, 0.17f, 0.94f * a));
            Box(new Rect(panel.x + 6, panel.y + 6, panel.width - 12, 16), new Color(Orange.r, Orange.g, Orange.b, a));
            Text(new Rect(0, y + 40, W, 120), "RUN OVER", 100, new Color(1, 1, 1, a));
            Text(new Rect(0, y + 170, W, 160), Mathf.RoundToInt(g.score).ToString("N0"), 150, new Color(Gold.r, Gold.g, Gold.b, a));
            if (g.newBest) { var nb = new Rect(W * 0.5f - 170, y + 330, 340, 70); Grad(nb, new Color(1f, 0.25f, 0.4f, a)); Text(nb, "NEW BEST!", 46, Color.white); }
            float ry = y + 430;
            Row(ry, "DISTANCE", Mathf.FloorToInt(g.dist) + " m", a);
            Row(ry + 90, "GLASS SMASHED", g.glassRun.ToString(), a);
            Row(ry + 180, "BEST COMBO", "x" + g.bestCombo, a);
            Row(ry + 270, "COINS", "+" + g.coinsRun, a);
            if (a >= 1f)
            {
                if (Button(new Rect(W * 0.5f - 340, y + 820, 680, 160), "PLAY AGAIN", Orange, 80)) g.StartRun();
                if (Button(new Rect(W * 0.5f - 220, y + 1010, 440, 120), "HOME", new Color(0.3f, 0.3f, 0.45f), 56)) g.GoHome();
            }
        }

        void Row(float y, string label, string value, float a)
        {
            Fill(new Rect(110, y + 78, W - 220, 2), new Color(1, 1, 1, 0.12f * a));
            Text(new Rect(110, y, 500, 80), label, 46, new Color(0.75f, 0.8f, 1f, a), TextAnchor.MiddleLeft, false);
            Text(new Rect(W - 610, y, 500, 80), value, 54, new Color(1, 1, 1, a), TextAnchor.MiddleRight, false);
        }
    }
}
