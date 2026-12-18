using System.Collections.Generic;
using UnityEngine;

namespace GlassBreaker
{
    /// <summary>Pooled effects: glass shards, glowing sparks and coin sparkles.</summary>
    public class Fx : MonoBehaviour
    {
        class P { public Transform t; public MeshRenderer r; public Vector3 v, spin; public float life, max, size; public bool shard; }
        readonly List<P> live = new List<P>(256);
        readonly Stack<P> shardPool = new Stack<P>(), sparkPool = new Stack<P>();
        Material shardMat;
        readonly Dictionary<Color, Material> sparkMats = new Dictionary<Color, Material>();

        public void SetGlass(Color c)
        {
            shardMat = Mats.Glass(new Color(c.r, c.g, c.b, 0.55f), Color.Lerp(c, Color.white, 0.6f));
            foreach (var p in shardPool) p.r.sharedMaterial = shardMat;
        }

        P Get(bool shard)
        {
            var pool = shard ? shardPool : sparkPool;
            if (pool.Count > 0) { var p = pool.Pop(); p.t.gameObject.SetActive(true); return p; }
            var go = new GameObject(shard ? "shard" : "spark");
            go.transform.SetParent(transform, false);
            var mf = go.AddComponent<MeshFilter>();
            mf.sharedMesh = shard ? Props.Shard(Random.Range(0, 6)) : Props.Halo();
            var r = go.AddComponent<MeshRenderer>();
            r.shadowCastingMode = UnityEngine.Rendering.ShadowCastingMode.Off; r.receiveShadows = false;
            r.sharedMaterial = shard ? shardMat : Mats.Additive;
            return new P { t = go.transform, r = r, shard = shard };
        }

        Material Spark(Color c)
        {
            if (!sparkMats.TryGetValue(c, out var m)) { m = Mats.AdditiveTint(c); sparkMats[c] = m; }
            return m;
        }

        /// <summary>Shatter burst for a pane centred at <paramref name="ctr"/> with half width hw and height h.</summary>
        public void Shatter(Vector3 ctr, float hw, float h, Color glow, float runnerSpeed, int count = 26)
        {
            for (int i = 0; i < count; i++)
            {
                var p = Get(true);
                p.r.sharedMaterial = shardMat;
                p.t.position = ctr + new Vector3(Random.Range(-hw, hw), Random.Range(-h * 0.5f, h * 0.5f), 0);
                p.t.rotation = Random.rotation;
                p.size = Random.Range(0.5f, 1.3f);
                p.t.localScale = Vector3.one * p.size;
                var outv = (p.t.position - ctr); outv.z = 0;
                p.v = outv.normalized * Random.Range(2f, 7f) + new Vector3(0, Random.Range(1f, 6f), runnerSpeed * Random.Range(0.55f, 1.05f));
                p.spin = Random.insideUnitSphere * 720f;
                p.life = 0; p.max = Random.Range(0.6f, 1.1f);
                live.Add(p);
            }
            Sparks(ctr, glow, 12, 6f, runnerSpeed * 0.8f);
        }

        public void Sparks(Vector3 at, Color c, int count, float force, float forward = 0f)
        {
            for (int i = 0; i < count; i++)
            {
                var p = Get(false);
                p.r.sharedMaterial = Spark(new Color(c.r, c.g, c.b, 0.9f));
                p.t.position = at;
                p.t.rotation = Quaternion.identity;
                p.size = Random.Range(0.25f, 0.6f);
                p.t.localScale = Vector3.one * p.size;
                p.v = Random.insideUnitSphere * force + new Vector3(0, force * 0.3f, forward);
                p.spin = Vector3.zero;
                p.life = 0; p.max = Random.Range(0.25f, 0.5f);
                live.Add(p);
            }
        }

        void Update()
        {
            float dt = Time.deltaTime;
            for (int i = live.Count - 1; i >= 0; i--)
            {
                var p = live[i];
                p.life += dt;
                if (p.life >= p.max)
                {
                    p.t.gameObject.SetActive(false);
                    (p.shard ? shardPool : sparkPool).Push(p);
                    live[i] = live[live.Count - 1]; live.RemoveAt(live.Count - 1);
                    continue;
                }
                p.v.y -= (p.shard ? 16f : 4f) * dt;
                var pos = p.t.position + p.v * dt;
                if (p.shard && pos.y < 0.05f) { pos.y = 0.05f; p.v.y *= -0.3f; p.v.x *= 0.6f; }
                p.t.position = pos;
                if (p.shard) p.t.rotation = Quaternion.Euler(p.spin * dt) * p.t.rotation;
                float k = 1f - p.life / p.max;
                p.t.localScale = Vector3.one * p.size * (p.shard ? Mathf.Min(1f, k * 2.5f) : k);
            }
        }

        public void Clear()
        {
            foreach (var p in live) { p.t.gameObject.SetActive(false); (p.shard ? shardPool : sparkPool).Push(p); }
            live.Clear();
        }

        public void Shift(float dz) { foreach (var p in live) p.t.position -= new Vector3(0, 0, dz); }
    }
}
