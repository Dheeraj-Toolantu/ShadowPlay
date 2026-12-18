using UnityEngine;

namespace GlassBreaker
{
    public enum State { Home, Runners, Worlds, Playing, Paused, Over }

    /// <summary>
    /// Game root. Created automatically when any scene loads (see <see cref="Boot"/>), so the project
    /// needs no prefabs or scene setup: it builds the camera, light, map, avatar and UI from code.
    /// </summary>
    public class Game : MonoBehaviour
    {
        public static Game I;

        public State state = State.Home;
        public WorldDef world;
        public CharDef chr;
        public Camera cam;
        public Light sun;
        public Runner runner;
        public Spawner spawner;
        public Track track;
        public Fx fx;
        public Sky sky;
        Transform worldRoot;

        // run stats
        public float speed, dist, score, runTime;
        public int coinsRun, glassRun, combo, bestCombo;
        public float comboT, shieldT, magnetT, slowT, hitStop;
        public bool newBest;
        public float overT;
        float camBlend, shake;

        public int Mult => Mathf.Clamp(1 + combo / 3, 1, 5);
        public float Difficulty => Mathf.Clamp01(dist / 3000f);

        [RuntimeInitializeOnLoadMethod(RuntimeInitializeLoadType.AfterSceneLoad)]
        static void Boot()
        {
            if (I == null) new GameObject("Glass Breaker").AddComponent<Game>();
        }

        void Awake()
        {
            I = this;
            Application.targetFrameRate = 60;
            Screen.sleepTimeout = SleepTimeout.NeverSleep;
            QualitySettings.vSyncCount = 0;
            QualitySettings.antiAliasing = 2;
            QualitySettings.shadows = ShadowQuality.Disable;

            cam = Camera.main;
            if (cam == null) { var cgo = new GameObject("Main Camera") { tag = "MainCamera" }; cam = cgo.AddComponent<Camera>(); cgo.AddComponent<AudioListener>(); }
            cam.clearFlags = CameraClearFlags.SolidColor;
            cam.nearClipPlane = 0.2f; cam.farClipPlane = 700f; cam.fieldOfView = 60f;
            cam.allowHDR = false; cam.allowMSAA = true;

            foreach (var l in FindObjectsOfType<Light>()) if (l.type == LightType.Directional) { sun = l; break; }
            if (sun == null) { sun = new GameObject("Sun").AddComponent<Light>(); sun.type = LightType.Directional; }
            sun.shadows = LightShadows.None;

            gameObject.AddComponent<Sfx>();
            gameObject.AddComponent<Ui>();

            worldRoot = new GameObject("World").transform;
            track = new GameObject("Track").AddComponent<Track>(); track.transform.SetParent(worldRoot, false);
            spawner = new GameObject("Spawner").AddComponent<Spawner>(); spawner.transform.SetParent(worldRoot, false);
            fx = new GameObject("Fx").AddComponent<Fx>(); fx.transform.SetParent(worldRoot, false);
            runner = new GameObject("Runner").AddComponent<Runner>(); runner.transform.SetParent(worldRoot, false);
            runner.Init();
            sky = new GameObject("Sky").AddComponent<Sky>();
            sky.follow = cam.transform;

            chr = Catalog.Character(Save.CharId);
            if (!Save.Owns(chr)) chr = Catalog.Characters[0];
            world = Catalog.World(Save.WorldId);
            if (!Save.Unlocked(world)) world = Catalog.Worlds[0];
            runner.SetAvatar(chr);
            ApplyWorld(world);
            GoHome();
            Sfx.I.Music(true);
        }

        // ------------------------------------------------------------------ selection
        public void ApplyWorld(WorldDef w)
        {
            world = w;
            cam.backgroundColor = w.fog;
            sky.Apply(w, sun);
            track.Build(w, runner.z);
            spawner.SetWorld(w);
            fx.SetGlass(w.glass);
        }

        public void PreviewCharacter(CharDef c)
        {
            if (runner.avatar && runner.avatar.Def == c) return;
            runner.SetAvatar(c);
            runner.avatar.pose = Pose.Cheer;
            HomePose();
        }

        // ------------------------------------------------------------------ states
        public void GoHome()
        {
            Time.timeScale = 1f;
            spawner.Clear(); fx.Clear();
            if (runner.avatar.Def != chr) runner.SetAvatar(chr);
            runner.ResetRun(0f);
            track.Restart(0f);
            state = State.Home;
            HomePose();
            camBlend = 0f;
        }

        void HomePose()
        {
            runner.avatar.pose = state == State.Runners ? Pose.Cheer : Pose.Idle;
            runner.transform.rotation = Quaternion.identity;   // faces +z, towards the menu camera
            runner.UpdateShadow();
        }

        public void StartRun()
        {
            Time.timeScale = 1f;
            if (runner.avatar.Def != chr) runner.SetAvatar(chr);
            runner.ResetRun(0f);
            track.Restart(0f);
            spawner.StartRun(0f, !Save.TutorialDone);
            fx.Clear();
            speed = Tune.BaseSpeed; dist = 0; score = 0; runTime = 0;
            coinsRun = 0; glassRun = 0; combo = 0; bestCombo = 0; comboT = 0;
            shieldT = 0; magnetT = 0; slowT = 0; hitStop = 0; newBest = false;
            state = State.Playing;
            camBlend = 0f;
            Swipe.Reset();
            Ui.I.Banner("SMASH THE GLASS!", world.neonB);
        }

        public void Pause(bool p)
        {
            if (p && state == State.Playing) { state = State.Paused; Time.timeScale = 0f; }
            else if (!p && state == State.Paused) { state = State.Playing; Time.timeScale = 1f; Swipe.Reset(); }
        }

        void OnApplicationPause(bool paused) { if (paused) Pause(true); }

        void GameOver()
        {
            state = State.Over;
            overT = 0f;
            Time.timeScale = 1f;
            runner.avatar.pose = Pose.Crash;
            Sfx.I.Crash();
            shake = 0.6f;
            int total = Mathf.RoundToInt(score);
            if (total > Save.BestScore) { Save.BestScore = total; newBest = true; }
            if ((int)dist > Save.BestDist) Save.BestDist = (int)dist;
            Save.Coins += coinsRun;
            if (dist > 150f) Save.TutorialDone = true;
        }

        // ------------------------------------------------------------------ events from the spawner
        public void OnCoin(Vector3 at)
        {
            coinsRun++;
            score += 5 * Mult;
            Sfx.I.Coin();
            fx.Sparks(at, new Color(1f, 0.85f, 0.3f), 4, 3f, speed * 0.7f);
        }

        public void OnPower(OKind k)
        {
            Sfx.I.Power();
            if (k == OKind.Magnet) { magnetT = 10f; Ui.I.Banner("COIN MAGNET!", new Color(1f, 0.3f, 0.35f)); }
            else { shieldT = 12f; Ui.I.Banner("SHIELD!", new Color(0.3f, 0.9f, 1f)); }
        }

        public void OnGlassHit(Obst o, Vector3 at)
        {
            if (o.dead) return;
            o.hp -= 1f;
            o.flash = 0.25f;
            o.mat.SetFloat("_Damage", 1f - Mathf.Max(0f, o.hp) / o.maxHp);
            fx.Sparks(at, Color.white, 5, 5f, speed * 0.5f);
            if (o.hp > 0f) { Sfx.I.Throw(); return; }
            bool boss = o.gtype == GlassType.Boss;
            spawner.Break(o);
            Sfx.I.Shatter(boss);
            fx.Shatter(new Vector3(o.x, boss ? 2.2f : 1.6f, o.z), boss ? 3.6f : 1.05f, boss ? 4f : 2.9f, o.mat.GetColor("_Edge"), speed, boss ? 70 : 26);
            glassRun++;
            combo = comboT > 0f ? combo + 1 : 1;
            bestCombo = Mathf.Max(bestCombo, combo);
            comboT = Tune.ComboWindow;
            int pts = GlassInfo.Score(o.gtype) * Mult;
            score += pts;
            coinsRun += GlassInfo.Coins(o.gtype);
            Ui.I.Popup("+" + pts, at, o.gtype == GlassType.Standard ? world.glass : new Color(1f, 0.8f, 0.3f));
            if (combo >= 3 && combo % 3 == 0) Ui.I.Banner("COMBO x" + Mult + "!", new Color(1f, 0.78f, 0.2f));
            if (boss) { slowT = 0.9f; shake = 0.35f; Ui.I.Banner("BOSS GLASS SMASHED!", new Color(1f, 0.8f, 0.3f)); }
            else shake = Mathf.Max(shake, 0.08f);
        }

        // ------------------------------------------------------------------ main loop
        void Update()
        {
            float dt = Time.deltaTime;
            switch (state)
            {
                case State.Playing: Play(dt); break;
                case State.Over:
                    overT += dt;
                    runner.UpdateShadow();
                    break;
            }
            track.Tick(cam.transform.position.z - (state == State.Playing ? 0f : 60f));
            if (runner.z > Tune.RecenterAt && state == State.Playing) Recenter();
        }

        void Play(float rawDt)
        {
            // slow motion after a boss smash
            if (slowT > 0f) { slowT -= Time.unscaledDeltaTime; Time.timeScale = slowT > 0f ? 0.35f : 1f; }
            float dt = rawDt;
            runTime += dt;

            var gest = Swipe.Poll();
            switch (gest)
            {
                case Gesture.Left: if (runner.Move(-1)) Sfx.I.Lane(); break;
                case Gesture.Right: if (runner.Move(1)) Sfx.I.Lane(); break;
                case Gesture.Up: if (runner.Jump()) Sfx.I.Jump(); break;
                case Gesture.Down: if (runner.Slide()) Sfx.I.Slide(); break;
                case Gesture.Tap: if (spawner.Throw(runner, speed)) Sfx.I.Throw(); break;
            }

            speed = Tune.BaseSpeed * Mathf.Lerp(1f, Tune.MaxSpeedMul, Mathf.Clamp01(dist / Tune.SpeedRampDist));
            runner.Tick(dt, speed, shieldT > 0f);
            dist += speed * dt;
            score += speed * dt * 0.5f;
            if (comboT > 0f) { comboT -= dt; if (comboT <= 0f) combo = 0; }
            if (shieldT > 0f) shieldT -= dt;
            if (magnetT > 0f) magnetT -= dt;

            spawner.Spawn(runner.z, speed, Difficulty);
            var hit = spawner.Tick(runner, dt, magnetT > 0f ? 9f : 0f);
            if (hit != null)
            {
                if (shieldT > 0f)
                {
                    shieldT = 0f;
                    if (hit.kind == OKind.Glass) { hit.hp = 0.5f; OnGlassHit(hit, new Vector3(hit.x, 1.6f, hit.z)); }
                    else { hit.dead = true; hit.go.SetActive(false); fx.Sparks(new Vector3(hit.x, 1f, hit.z), new Color(0.3f, 0.9f, 1f), 20, 8f, speed); }
                    Sfx.I.Shatter(true);
                    shake = 0.25f;
                }
                else GameOver();
            }
        }

        void Recenter()
        {
            float dz = runner.z;
            runner.Shift(dz); track.Shift(dz); spawner.Shift(dz); fx.Shift(dz);
            cam.transform.position -= new Vector3(0, 0, dz);
        }

        void LateUpdate()
        {
            float dt = Time.unscaledDeltaTime;
            Vector3 r = runner.transform.position;
            Vector3 pos, look;
            float fov = 60f;
            switch (state)
            {
                case State.Playing:
                case State.Paused:
                case State.Over:
                {
                    float back = state == State.Over ? 7.5f + Mathf.Min(overT, 1f) * 2f : 6.3f;
                    pos = new Vector3(runner.x * 0.6f, 3.2f + runner.y * 0.35f + (state == State.Over ? 1.5f : 0f), r.z - back);
                    look = new Vector3(runner.x * 0.75f, 1.35f + runner.y * 0.45f, r.z + 8f);
                    fov = 60f + (speed / Tune.BaseSpeed - 1f) * 14f;
                    break;
                }
                case State.Worlds:
                    pos = new Vector3(Mathf.Sin(Time.unscaledTime * 0.2f) * 1.5f, 6.5f, r.z - 9f);
                    look = new Vector3(0, 2.5f, r.z + 30f);
                    fov = 62f;
                    break;
                case State.Runners:
                    pos = new Vector3(0.0f, 1.35f, r.z + 3.4f);
                    look = new Vector3(0, 1.05f, r.z);
                    fov = 52f;
                    break;
                default:
                {
                    float t = Time.unscaledTime * 0.25f;
                    pos = new Vector3(Mathf.Sin(t) * 1.1f, 1.45f + Mathf.Sin(t * 0.7f) * 0.1f, r.z + 4.3f);
                    look = new Vector3(0, 1.15f, r.z);
                    fov = 58f;
                    break;
                }
            }
            // sun from behind the camera so the runner (or its face on the menus) is lit
            Quaternion sunRot = state == State.Home || state == State.Runners
                ? Quaternion.Euler(world.sunPitch + 25f, 160f, 0)
                : Quaternion.Euler(world.sunPitch + 22f, 18f, 0);
            sun.transform.rotation = Quaternion.Slerp(sun.transform.rotation, sunRot, 1f - Mathf.Exp(-dt * 3f));

            camBlend = Mathf.Min(1f, camBlend + dt * 1.6f);
            float k = camBlend < 1f ? Mathf.SmoothStep(0, 1, camBlend) * 0.2f + 0.02f : 1f - Mathf.Exp(-dt * 10f);
            if (state == State.Playing && camBlend >= 1f)
            {
                // follow tightly on z, smoothly on x/y
                var p = cam.transform.position;
                p.x = Mathf.Lerp(p.x, pos.x, 1f - Mathf.Exp(-dt * 8f));
                p.y = Mathf.Lerp(p.y, pos.y, 1f - Mathf.Exp(-dt * 6f));
                p.z = pos.z;
                cam.transform.position = p;
            }
            else cam.transform.position = Vector3.Lerp(cam.transform.position, pos, k);
            var want = Quaternion.LookRotation(look - cam.transform.position);
            cam.transform.rotation = Quaternion.Slerp(cam.transform.rotation, want, camBlend < 1f ? k * 1.5f : 1f - Mathf.Exp(-dt * 12f));
            cam.fieldOfView = Mathf.Lerp(cam.fieldOfView, fov, 1f - Mathf.Exp(-dt * 4f));
            if (shake > 0f)
            {
                shake -= dt;
                cam.transform.position += Random.insideUnitSphere * shake * 0.35f;
            }
        }
    }
}
