using System.Collections.Generic;
using UnityEngine;

namespace GlassBreaker
{
    public enum OKind { Glass, Truck, Car, Barrier, Beam, Coin, Magnet, Shield }

    public class Obst
    {
        public OKind kind;
        public int lane;
        public float x, z, hx, hz, y0, y1;
        public GameObject go;
        public Transform pane;
        public MeshRenderer paneR;
        public Material mat;
        public GlassType gtype;
        public float hp, maxHp, pending, flash, spin;
        public bool dead;
        public string poolKey;
    }

    /// <summary>
    /// Spawns rows of obstacles, coins and power-ups ahead of the runner, checks collisions,
    /// and flies the thrown balls to their glass targets. Every row leaves at least one way through.
    /// </summary>
    public class Spawner : MonoBehaviour
    {
        public readonly List<Obst> items = new List<Obst>(128);
        readonly Dictionary<string, Stack<GameObject>> pools = new Dictionary<string, Stack<GameObject>>();
        readonly Dictionary<GlassType, Material> glassTemplates = new Dictionary<GlassType, Material>();
        readonly List<Ball> balls = new List<Ball>();
        readonly Stack<Ball> ballPool = new Stack<Ball>();
        WorldDef world;
        float nextRowZ, nextBossZ, nextPowerZ;
        int rowCount;
        bool tutorial;
        float fireCooldown;

        class Ball { public Transform t, trail; public Obst target; public Vector3 vel; public float life; }

        // ------------------------------------------------------------------ setup
        public void SetWorld(WorldDef w)
        {
            world = w;
            Clear();
            foreach (var p in pools.Values) while (p.Count > 0) Destroy(p.Pop());
            pools.Clear();
            glassTemplates.Clear();
        }

        Color GlassTint(GlassType t) => t switch
        {
            GlassType.Reinforced => new Color(0.55f, 0.75f, 1f),
            GlassType.Crystal => new Color(0.85f, 0.55f, 1f),
            GlassType.Armoured => new Color(1f, 0.6f, 0.25f),
            GlassType.Boss => new Color(1f, 0.82f, 0.3f),
            _ => world.glass,
        };

        public void StartRun(float z, bool firstRun)
        {
            Clear();
            tutorial = firstRun;
            rowCount = 0;
            nextRowZ = z + 42f;
            nextBossZ = z + 700f;
            nextPowerZ = z + 260f;
        }

        public void Clear()
        {
            foreach (var o in items) Release(o);
            items.Clear();
            foreach (var b in balls) { b.t.gameObject.SetActive(false); ballPool.Push(b); }
            balls.Clear();
        }

        GameObject Take(string key, System.Func<GameObject> make)
        {
            if (pools.TryGetValue(key, out var st) && st.Count > 0) { var g = st.Pop(); g.SetActive(true); return g; }
            var go = make();
            go.transform.SetParent(transform, false);
            return go;
        }

        void Release(Obst o)
        {
            if (!o.go) return;
            o.go.SetActive(false);
            if (!pools.TryGetValue(o.poolKey, out var st)) pools[o.poolKey] = st = new Stack<GameObject>();
            st.Push(o.go);
        }

        static GameObject MeshObj(string name, Mesh mesh, Material mat)
        {
            var go = new GameObject(name);
            go.AddComponent<MeshFilter>().sharedMesh = mesh;
            var r = go.AddComponent<MeshRenderer>();
            r.sharedMaterial = mat;
            r.shadowCastingMode = UnityEngine.Rendering.ShadowCastingMode.Off; r.receiveShadows = false;
            return go;
        }

        Obst Add(OKind k, int lane, float z, string key, System.Func<GameObject> make)
        {
            var o = new Obst { kind = k, lane = lane, x = Tune.LaneX(lane), z = z, poolKey = key };
            o.go = Take(key, make);
            o.go.transform.localPosition = new Vector3(o.x, 0, z);
            o.go.transform.localRotation = Quaternion.identity;
            switch (k)
            {
                case OKind.Truck: o.hx = 1.1f; o.hz = 2.85f; o.y0 = 0; o.y1 = 3.6f; break;
                case OKind.Car: o.hx = 0.92f; o.hz = 1.7f; o.y0 = 0; o.y1 = 1.05f; break;
                case OKind.Barrier: o.hx = 1.05f; o.hz = 0.2f; o.y0 = 0; o.y1 = 0.95f; break;
                case OKind.Beam: o.hx = 1.2f; o.hz = 0.15f; o.y0 = 1.12f; o.y1 = 3.4f; break;
                case OKind.Glass: o.hx = 1.1f; o.hz = 0.12f; o.y0 = 0; o.y1 = 3f; break;
                default: o.hx = 0.6f; o.hz = 0.6f; o.y0 = 0.3f; o.y1 = 1.9f; break;
            }
            items.Add(o);
            return o;
        }

        Obst AddGlass(int lane, float z, GlassType t)
        {
            string key = "glass" + t;
            var o = Add(OKind.Glass, lane, z, key, () =>
            {
                var root = new GameObject(key);
                var tint = GlassTint(t);
                var frame = MeshObj("frame", Props.GlassFrame(t, tint), Mats.Lit);
                frame.transform.SetParent(root.transform, false);
                var pane = MeshObj("pane", Props.GlassPane(t), Mats.Glass(new Color(tint.r, tint.g, tint.b, 0.3f), Color.Lerp(tint, Color.white, 0.55f)));
                pane.transform.SetParent(root.transform, false);
                return root;
            });
            if (t == GlassType.Boss) { o.x = 0; o.hx = 3.7f; o.y1 = 4.2f; o.go.transform.localPosition = new Vector3(0, 0, z); }
            o.gtype = t;
            o.maxHp = o.hp = GlassInfo.Hp(t);
            o.pending = 0; o.flash = 0;
            o.pane = o.go.transform.GetChild(1);
            o.pane.gameObject.SetActive(true);
            o.go.transform.GetChild(0).gameObject.SetActive(true);
            o.paneR = o.pane.GetComponent<MeshRenderer>();
            o.mat = o.paneR.sharedMaterial;
            o.mat.SetFloat("_Damage", 0f);
            o.pane.localScale = Vector3.one;
            return o;
        }

        void AddTruck(int lane, float z) { int v = Random.Range(0, 4); Add(OKind.Truck, lane, z, "truck" + v, () => MeshObj("truck", Props.Truck(v), Mats.Lit)); }
        void AddCar(int lane, float z) { int v = Random.Range(0, 5); Add(OKind.Car, lane, z, "car" + v, () => MeshObj("car", Props.Car(v), Mats.Lit)); }
        void AddBarrier(int lane, float z) => Add(OKind.Barrier, lane, z, "barrier", () => MeshObj("barrier", Props.Barrier(), Mats.Lit));
        void AddBeam(int lane, float z) => Add(OKind.Beam, lane, z, "beam", () => MeshObj("beam", Props.Beam(), Mats.Lit));

        void AddCoin(int lane, float z, float y = 1.0f)
        {
            var o = Add(OKind.Coin, lane, z, "coin", () => MeshObj("coin", Props.Coin(), Mats.Lit));
            o.go.transform.localPosition = new Vector3(o.x, y, z);
            o.y0 = y - 0.5f; o.y1 = y + 0.5f; o.hx = 0.5f; o.hz = 0.5f;
            o.spin = z * 0.37f;
        }

        void AddPower(OKind k, int lane, float z)
        {
            var o = Add(k, lane, z, k.ToString(), () => MeshObj(k.ToString(), k == OKind.Magnet ? Props.Magnet() : Props.Shield(), Mats.Lit));
            o.go.transform.localPosition = new Vector3(o.x, 1.2f, z);
            o.go.transform.localScale = Vector3.one * 1.3f;
        }

        // ------------------------------------------------------------------ row patterns
        public void Spawn(float runnerZ, float speed, float difficulty)
        {
            while (nextRowZ < runnerZ + Tune.SpawnAhead)
            {
                float z = nextRowZ;
                float gap = speed * Mathf.Lerp(1.75f, 1.12f, difficulty);
                if (tutorial && rowCount < 5) { TutorialRow(rowCount, z); gap = speed * 2.2f; }
                else if (z >= nextBossZ) { BossRow(z); nextBossZ = z + Random.Range(800f, 1000f); gap = speed * 2.0f; }
                else Row(z, difficulty);
                rowCount++;
                nextRowZ = z + Mathf.Max(16f, gap);
            }
        }

        void TutorialRow(int i, float z)
        {
            switch (i)
            {
                case 0: for (int l = 0; l < 3; l++) AddGlass(l, z, GlassType.Standard); break;
                case 1: AddTruck(0, z); AddTruck(2, z); CoinLine(1, z - 12f, z + 10f); break;
                case 2: for (int l = 0; l < 3; l++) AddBarrier(l, z); CoinArc(1, z); break;
                case 3: for (int l = 0; l < 3; l++) AddBeam(l, z); break;
                case 4: AddGlass(1, z, GlassType.Reinforced); AddTruck(0, z + 2f); AddTruck(2, z + 2f); break;
            }
        }

        void BossRow(float z)
        {
            AddGlass(1, z, GlassType.Boss);
            for (int l = 0; l < 3; l++) CoinLine(l, z + 4f, z + 14f);
        }

        void Row(float z, float d)
        {
            int free = Random.Range(0, 3);
            float r = Random.value;
            if (r < 0.24f)
            {
                // glass wall: smash through any lane
                for (int l = 0; l < 3; l++) AddGlass(l, z, PickGlass(d));
                CoinLine(free, z + 3f, z + 12f);
            }
            else if (r < 0.42f)
            {
                // trucks with one open lane (sometimes protected by glass)
                for (int l = 0; l < 3; l++) if (l != free) AddTruck(l, z);
                if (Random.value < 0.45f) AddGlass(free, z - 3.2f, PickGlass(d)); else CoinLine(free, z - 8f, z + 6f);
            }
            else if (r < 0.56f)
            {
                // barricades to jump, coins in an arc
                for (int l = 0; l < 3; l++) if (d > 0.25f || l != free) AddBarrier(l, z);
                CoinArc(free, z);
            }
            else if (r < 0.68f)
            {
                // gantry to slide under
                for (int l = 0; l < 3; l++) AddBeam(l, z);
                CoinLine(free, z - 4f, z + 4f, 0.6f);
            }
            else if (r < 0.82f)
            {
                // parked cars: jump or dodge
                int other = (free + Random.Range(1, 3)) % 3;
                AddCar(other, z);
                if (d > 0.4f) AddCar(3 - free - other, z + Random.Range(-1f, 1f));
                CoinArc(other, z);
            }
            else
            {
                // mixed: one truck, one glass, one barrier
                int a = free, b = (free + 1) % 3, c = (free + 2) % 3;
                AddGlass(a, z, PickGlass(d));
                AddTruck(b, z + 2f);
                if (Random.value < 0.5f) AddBarrier(c, z); else AddCar(c, z);
            }
            if (z >= nextPowerZ)
            {
                nextPowerZ = z + Random.Range(380f, 560f);
                AddPower(Random.value < 0.5f ? OKind.Magnet : OKind.Shield, free, z + 9f);
            }
        }

        GlassType PickGlass(float d)
        {
            float r = Random.value;
            if (r < 0.1f) return GlassType.Crystal;
            if (r < 0.1f + 0.25f * d) return GlassType.Reinforced;
            if (r < 0.1f + 0.35f * d) return GlassType.Armoured;
            return GlassType.Standard;
        }

        void CoinLine(int lane, float z0, float z1, float y = 1.0f) { for (float z = z0; z <= z1; z += 2.2f) AddCoin(lane, z, y); }

        void CoinArc(int lane, float zc)
        {
            for (int i = -3; i <= 3; i++)
            {
                float t = (i + 3) / 6f;
                AddCoin(lane, zc + i * 1.6f, 1.0f + 4f * t * (1 - t) * 2.2f);
            }
        }

        // ------------------------------------------------------------------ per-frame update
        /// <summary>Returns the obstacle the runner crashed into, or null.</summary>
        public Obst Tick(Runner run, float dt, float magnetRange)
        {
            var g = Game.I;
            Bounds rb = run.Box;
            Obst hit = null;
            for (int i = items.Count - 1; i >= 0; i--)
            {
                var o = items[i];
                if (o.z < run.z - 12f) { Release(o); items.RemoveAt(i); continue; }
                if (o.dead) continue;
                var tr = o.go.transform;
                switch (o.kind)
                {
                    case OKind.Coin:
                    {
                        o.spin += dt * 4f;
                        tr.localRotation = Quaternion.Euler(0, o.spin * Mathf.Rad2Deg, 0);
                        Vector3 p = tr.localPosition;
                        Vector3 target = new Vector3(run.x, run.y + 1f, run.z);
                        float dist = Vector3.Distance(p, target);
                        if (magnetRange > 0 && dist < magnetRange)
                        {
                            p = Vector3.MoveTowards(p, target, (30f + g.speed) * dt);
                            tr.localPosition = p; o.x = p.x; o.z = p.z;
                        }
                        if (Vector3.Distance(p, target) < 1.05f) { o.dead = true; o.go.SetActive(false); g.OnCoin(p); }
                        continue;
                    }
                    case OKind.Magnet:
                    case OKind.Shield:
                    {
                        tr.localRotation = Quaternion.Euler(0, Time.time * 140f, 0);
                        tr.localPosition = new Vector3(o.x, 1.2f + Mathf.Sin(Time.time * 3f) * 0.15f, o.z);
                        if (Mathf.Abs(o.z - run.z) < 1f && Mathf.Abs(o.x - run.x) < 1.2f) { o.dead = true; o.go.SetActive(false); g.OnPower(o.kind); }
                        continue;
                    }
                    case OKind.Glass:
                        if (o.flash > 0) { o.flash -= dt; o.pane.localScale = Vector3.one * (1f + o.flash * 0.25f); }
                        break;
                }
                if (Mathf.Abs(o.z - run.z) > o.hz + Tune.RunnerHZ + 0.1f) continue;
                if (Mathf.Abs(o.x - rb.center.x) > o.hx + Tune.RunnerHX - 0.15f) continue;
                float ry0 = rb.min.y, ry1 = rb.max.y;
                if (ry1 <= o.y0 + 0.05f || ry0 >= o.y1 - 0.08f) continue;
                hit = o;
            }
            UpdateBalls(dt);
            fireCooldown -= dt;
            return hit;
        }

        // ------------------------------------------------------------------ throwing
        public bool Throw(Runner run, float speed)
        {
            if (fireCooldown > 0f) return false;
            fireCooldown = Tune.FireInterval;
            Obst best = null; float bestScore = float.MaxValue;
            foreach (var o in items)
            {
                if (o.kind != OKind.Glass || o.dead || o.hp - o.pending <= 0f) continue;
                float dz = o.z - run.z;
                if (dz < 1.5f || dz > Tune.TargetRange) continue;
                float lanePenalty = Mathf.Abs(o.x - run.x) > o.hx ? 30f : 0f;
                float s = dz + lanePenalty;
                if (s < bestScore) { bestScore = s; best = o; }
            }
            var b = ballPool.Count > 0 ? ballPool.Pop() : NewBall();
            b.t.gameObject.SetActive(true);
            b.t.position = run.avatar.HandR;
            b.target = best;
            b.life = 0f;
            if (best != null) best.pending += 1f;
            b.vel = new Vector3(0, 0.5f, speed + Tune.BallSpeed);
            balls.Add(b);
            run.avatar.Throw();
            return true;
        }

        Ball NewBall()
        {
            var go = MeshObj("ball", Props.Ball(), Mats.Lit);
            go.transform.SetParent(transform, false);
            var trail = MeshObj("trail", Props.Halo(), Mats.AdditiveTint(new Color(0.6f, 0.9f, 1f, 0.8f)));
            trail.transform.SetParent(go.transform, false);
            trail.transform.localPosition = new Vector3(0, 0, -0.9f);
            trail.transform.localRotation = Quaternion.Euler(90, 0, 0);
            trail.transform.localScale = new Vector3(0.55f, 2.2f, 1f);
            return new Ball { t = go.transform, trail = trail.transform };
        }

        void UpdateBalls(float dt)
        {
            var g = Game.I;
            for (int i = balls.Count - 1; i >= 0; i--)
            {
                var b = balls[i];
                b.life += dt;
                Vector3 p = b.t.position;
                if (b.target != null && !b.target.dead)
                {
                    var o = b.target;
                    Vector3 aim = new Vector3(o.x, o.gtype == GlassType.Boss ? 2.2f : 1.6f, o.z);
                    float sp = g.speed + Tune.BallSpeed;
                    Vector3 to = aim - p;
                    if (to.magnitude <= sp * dt + 0.2f)
                    {
                        o.pending = Mathf.Max(0f, o.pending - 1f);
                        g.OnGlassHit(o, aim);
                        Kill(i); continue;
                    }
                    b.vel = to.normalized * sp;
                }
                else if (b.target != null) { b.target = null; }
                p += b.vel * dt;
                b.t.position = p;
                if (b.vel.sqrMagnitude > 0.01f) b.t.rotation = Quaternion.LookRotation(b.vel);
                if (b.life > 1.6f) Kill(i);
            }
        }

        void Kill(int i)
        {
            var b = balls[i];
            b.t.gameObject.SetActive(false);
            ballPool.Push(b);
            balls[i] = balls[balls.Count - 1]; balls.RemoveAt(balls.Count - 1);
        }

        /// <summary>Remove a broken pane (keeps the frame standing).</summary>
        public void Break(Obst o)
        {
            o.dead = true;
            o.pane.gameObject.SetActive(false);
        }

        public void Shift(float dz)
        {
            nextRowZ -= dz; nextBossZ -= dz; nextPowerZ -= dz;
            foreach (var o in items)
            {
                o.z -= dz;
                if (o.go) o.go.transform.localPosition -= new Vector3(0, 0, dz);
            }
            foreach (var b in balls) b.t.position -= new Vector3(0, 0, dz);
        }
    }
}
