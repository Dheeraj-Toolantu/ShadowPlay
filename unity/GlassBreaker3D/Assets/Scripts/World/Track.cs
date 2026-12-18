using System.Collections.Generic;
using UnityEngine;

namespace GlassBreaker
{
    /// <summary>Streams scenery chunks in front of the camera and recycles the ones behind it.</summary>
    public class Track : MonoBehaviour
    {
        const int Variants = 5;
        const int Count = Tune.ChunksAhead + 3;
        readonly List<ChunkMeshes> variants = new List<ChunkMeshes>();
        readonly List<Transform> chunks = new List<Transform>();
        float nextZ;
        int seq;

        public void Build(WorldDef w, float startZ)
        {
            foreach (var v in variants) { Destroy(v.lit); Destroy(v.glow); }
            variants.Clear();
            for (int i = 0; i < Variants; i++) variants.Add(MapGen.Build(w, i));
            if (chunks.Count == 0)
                for (int i = 0; i < Count; i++)
                {
                    var go = new GameObject("chunk");
                    go.transform.SetParent(transform, false);
                    var lit = new GameObject("lit"); lit.transform.SetParent(go.transform, false);
                    lit.AddComponent<MeshFilter>(); var lr = lit.AddComponent<MeshRenderer>(); lr.sharedMaterial = Mats.Lit;
                    var glow = new GameObject("glow"); glow.transform.SetParent(go.transform, false);
                    glow.AddComponent<MeshFilter>(); var gr = glow.AddComponent<MeshRenderer>(); gr.sharedMaterial = Mats.Additive;
                    foreach (var r in new[] { lr, gr }) { r.shadowCastingMode = UnityEngine.Rendering.ShadowCastingMode.Off; r.receiveShadows = false; }
                    chunks.Add(go.transform);
                }
            Restart(startZ);
        }

        public void Restart(float startZ)
        {
            nextZ = Mathf.Floor(startZ / Tune.ChunkLen) * Tune.ChunkLen - 2 * Tune.ChunkLen;
            seq = 0;
            foreach (var c in chunks) Place(c);
        }

        void Place(Transform c)
        {
            c.localPosition = new Vector3(0, 0, nextZ);
            var v = variants[(seq * 3 + (seq / Variants)) % Variants];
            c.GetChild(0).GetComponent<MeshFilter>().sharedMesh = v.lit;
            c.GetChild(1).GetComponent<MeshFilter>().sharedMesh = v.glow;
            nextZ += Tune.ChunkLen;
            seq++;
        }

        /// <summary>Recycle chunks that are fully behind <paramref name="viewZ"/>.</summary>
        public void Tick(float viewZ)
        {
            foreach (var c in chunks)
                if (c.localPosition.z + Tune.ChunkLen < viewZ - 12f) Place(c);
        }

        public void Shift(float dz)
        {
            foreach (var c in chunks) c.localPosition -= new Vector3(0, 0, dz);
            nextZ -= dz;
        }
    }
}
