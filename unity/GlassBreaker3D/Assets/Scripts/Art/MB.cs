using System.Collections.Generic;
using UnityEngine;

namespace GlassBreaker
{
    /// <summary>
    /// Procedural mesh builder. Everything in the game (avatar, trucks, buildings, roads) is made from
    /// boxes, cylinders and spheres with vertex colours, so a whole scenery chunk is one draw call.
    /// Colour alpha below 1 makes a surface glow in the Lit shader (see GB_Lit.shader).
    /// Faces are wound clockwise from the front, as Unity expects.
    /// </summary>
    public class MB
    {
        readonly List<Vector3> v = new List<Vector3>(1024);
        readonly List<Vector3> n = new List<Vector3>(1024);
        readonly List<Color> c = new List<Color>(1024);
        readonly List<Vector2> uv = new List<Vector2>(1024);
        readonly List<int> t = new List<int>(2048);
        readonly Stack<Matrix4x4> stack = new Stack<Matrix4x4>();

        /// <summary>Current local-to-mesh transform applied to everything that is added.</summary>
        public Matrix4x4 M = Matrix4x4.identity;

        public int VertexCount => v.Count;

        public void Clear() { v.Clear(); n.Clear(); c.Clear(); uv.Clear(); t.Clear(); M = Matrix4x4.identity; stack.Clear(); }

        public void Push(Vector3 pos, Quaternion rot, Vector3 scale) { stack.Push(M); M = M * Matrix4x4.TRS(pos, rot, scale); }
        public void Push(Vector3 pos, Quaternion rot) => Push(pos, rot, Vector3.one);
        public void Push(Vector3 pos) => Push(pos, Quaternion.identity, Vector3.one);
        public void Pop() { M = stack.Pop(); }

        int Add(Vector3 p, Vector3 nn, Color col, Vector2 u)
        {
            v.Add(M.MultiplyPoint3x4(p));
            n.Add(M.MultiplyVector(nn).normalized);
            c.Add(col);
            uv.Add(u);
            return v.Count - 1;
        }

        static readonly Vector2 Mid = new Vector2(0.5f, 0.5f);

        /// <summary>Quad a-b-c-d, clockwise when seen from the front (a bottom-left, b top-left, c top-right, d bottom-right).</summary>
        public void Quad(Vector3 a, Vector3 b, Vector3 cc, Vector3 d, Color col, bool uvs = false)
        {
            var nn = Vector3.Cross(b - a, cc - a);
            if (nn.sqrMagnitude < 1e-12f) nn = Vector3.Cross(cc - a, d - a);
            nn.Normalize();
            int i0 = Add(a, nn, col, uvs ? new Vector2(0, 0) : Mid);
            int i1 = Add(b, nn, col, uvs ? new Vector2(0, 1) : Mid);
            int i2 = Add(cc, nn, col, uvs ? new Vector2(1, 1) : Mid);
            int i3 = Add(d, nn, col, uvs ? new Vector2(1, 0) : Mid);
            t.Add(i0); t.Add(i1); t.Add(i2);
            t.Add(i0); t.Add(i2); t.Add(i3);
        }

        /// <summary>Quad with a colour per corner (gradients for the sky).</summary>
        public void QuadC(Vector3 a, Vector3 b, Vector3 cc, Vector3 d, Color ca, Color cb, Color ccol, Color cd)
        {
            var nn = Vector3.Cross(b - a, cc - a).normalized;
            int i0 = Add(a, nn, ca, Mid), i1 = Add(b, nn, cb, Mid), i2 = Add(cc, nn, ccol, Mid), i3 = Add(d, nn, cd, Mid);
            t.Add(i0); t.Add(i1); t.Add(i2); t.Add(i0); t.Add(i2); t.Add(i3);
        }

        /// <summary>Flat disc made of a triangle fan, centre colour fading to the rim colour.</summary>
        public void Fan(Vector3 ctr, Vector3 right, Vector3 up, int seg, Color centre, Color rim)
        {
            var nn = Vector3.Cross(up, right).normalized;
            int c0 = Add(ctr, nn, centre, Mid);
            int first = v.Count;
            for (int i = 0; i <= seg; i++)
            {
                float a = Mathf.PI * 2 * i / seg;
                Add(ctr + right * Mathf.Cos(a) + up * Mathf.Sin(a), nn, rim, Mid);
            }
            for (int i = 0; i < seg; i++) { t.Add(c0); t.Add(first + i + 1); t.Add(first + i); }
        }

        public void Tri(Vector3 a, Vector3 b, Vector3 cc, Color col)
        {
            var nn = Vector3.Cross(b - a, cc - a).normalized;
            int i0 = Add(a, nn, col, Mid), i1 = Add(b, nn, col, Mid), i2 = Add(cc, nn, col, Mid);
            t.Add(i0); t.Add(i1); t.Add(i2);
        }

        /// <summary>Face centred on <paramref name="ctr"/>, half-extents r (right) and u (up); it faces cross(u, r).</summary>
        public void Face(Vector3 ctr, Vector3 r, Vector3 u, Color col, bool uvs = false)
            => Quad(ctr - r - u, ctr - r + u, ctr + r + u, ctr + r - u, col, uvs);

        /// <summary>Axis-aligned box (in the current transform). Optional separate top colour.</summary>
        public void Box(Vector3 ctr, Vector3 size, Color col, Color? top = null, bool bottom = false)
        {
            var h = size * 0.5f;
            Vector3 X = new Vector3(h.x, 0, 0), Y = new Vector3(0, h.y, 0), Z = new Vector3(0, 0, h.z);
            Face(ctr + Z, -X, Y, col);            // front (+z)
            Face(ctr - Z, X, Y, col);             // back (-z)
            Face(ctr + X, Z, Y, col);             // right
            Face(ctr - X, -Z, Y, col);            // left
            Face(ctr + Y, X, Z, top ?? col);      // top
            if (bottom) Face(ctr - Y, X, -Z, col);
        }

        /// <summary>Box from min/max corners.</summary>
        public void BoxMinMax(Vector3 min, Vector3 max, Color col, Color? top = null, bool bottom = false)
            => Box((min + max) * 0.5f, max - min, col, top, bottom);

        /// <summary>Vertical frustum/cylinder around local Y with smooth sides. r1 = 0 gives a cone.</summary>
        public void Frustum(Vector3 baseCtr, float r0, float r1, float h, int seg, Color col, bool caps = true, Color? capCol = null)
        {
            float slope = (r0 - r1) / Mathf.Max(h, 1e-4f);
            for (int i = 0; i < seg; i++)
            {
                float a0 = i * Mathf.PI * 2 / seg, a1 = (i + 1) * Mathf.PI * 2 / seg;
                Vector3 d0 = new Vector3(Mathf.Cos(a0), 0, Mathf.Sin(a0)), d1 = new Vector3(Mathf.Cos(a1), 0, Mathf.Sin(a1));
                Vector3 n0 = (d0 + Vector3.up * slope).normalized, n1 = (d1 + Vector3.up * slope).normalized;
                int i0 = Add(baseCtr + d0 * r0, n0, col, Mid);
                int i1 = Add(baseCtr + d0 * r1 + Vector3.up * h, n0, col, Mid);
                int i2 = Add(baseCtr + d1 * r1 + Vector3.up * h, n1, col, Mid);
                int i3 = Add(baseCtr + d1 * r0, n1, col, Mid);
                t.Add(i0); t.Add(i1); t.Add(i2); t.Add(i0); t.Add(i2); t.Add(i3);
                if (caps)
                {
                    var cc = capCol ?? col;
                    if (r1 > 0.001f) Tri(baseCtr + Vector3.up * h, baseCtr + d1 * r1 + Vector3.up * h, baseCtr + d0 * r1 + Vector3.up * h, cc);
                    Tri(baseCtr, baseCtr + d0 * r0, baseCtr + d1 * r0, cc);
                }
            }
        }

        public void Cyl(Vector3 baseCtr, float r, float h, int seg, Color col, bool caps = true) => Frustum(baseCtr, r, r, h, seg, col, caps);

        /// <summary>Cylinder lying along local X (wheels, pipes).</summary>
        public void CylX(Vector3 ctr, float r, float len, int seg, Color col, Color? capCol = null)
        {
            Push(ctr, Quaternion.Euler(0, 0, -90));
            Frustum(new Vector3(0, -len * 0.5f, 0), r, r, len, seg, col, true, capCol);
            Pop();
        }

        /// <summary>Cylinder lying along local Z.</summary>
        public void CylZ(Vector3 ctr, float r, float len, int seg, Color col)
        {
            Push(ctr, Quaternion.Euler(90, 0, 0));
            Frustum(new Vector3(0, -len * 0.5f, 0), r, r, len, seg, col, true);
            Pop();
        }

        /// <summary>Smooth ellipsoid.</summary>
        public void Sphere(Vector3 ctr, Vector3 radii, int seg, Color col, int rings = -1)
        {
            if (rings < 0) rings = Mathf.Max(3, seg / 2);
            int start = v.Count;
            for (int j = 0; j <= rings; j++)
            {
                float lat = Mathf.PI * j / rings;
                float y = Mathf.Cos(lat), s = Mathf.Sin(lat);
                for (int i = 0; i <= seg; i++)
                {
                    float lon = Mathf.PI * 2 * i / seg;
                    var unit = new Vector3(Mathf.Cos(lon) * s, y, Mathf.Sin(lon) * s);
                    var p = Vector3.Scale(unit, radii);
                    var nn = new Vector3(unit.x / radii.x, unit.y / radii.y, unit.z / radii.z).normalized;
                    Add(ctr + p, nn, col, Mid);
                }
            }
            int row = seg + 1;
            for (int j = 0; j < rings; j++)
                for (int i = 0; i < seg; i++)
                {
                    int top0 = start + j * row + i, top1 = top0 + 1, bot0 = top0 + row, bot1 = bot0 + 1;
                    t.Add(bot0); t.Add(top0); t.Add(top1);
                    t.Add(bot0); t.Add(top1); t.Add(bot1);
                }
        }

        public void Sphere(Vector3 ctr, float r, int seg, Color col) => Sphere(ctr, new Vector3(r, r, r), seg, col);

        /// <summary>Camera-independent flat glow card (for additive halos); uses the full 0..1 uv square.</summary>
        public void GlowCard(Vector3 ctr, Vector3 right, Vector3 up, Color col) => Face(ctr, right, up, col, true);

        public Mesh ToMesh(string name = "mesh")
        {
            var m = new Mesh { name = name };
            if (v.Count > 65000) m.indexFormat = UnityEngine.Rendering.IndexFormat.UInt32;
            m.SetVertices(v);
            m.SetNormals(n);
            m.SetColors(c);
            m.SetUVs(0, uv);
            m.SetTriangles(t, 0);
            m.RecalculateBounds();
            return m;
        }

        /// <summary>Build a mesh, attach it to a new child object, return the object.</summary>
        public GameObject Spawn(string name, Transform parent, Material mat)
        {
            var go = new GameObject(name);
            go.transform.SetParent(parent, false);
            go.AddComponent<MeshFilter>().sharedMesh = ToMesh(name);
            var r = go.AddComponent<MeshRenderer>();
            r.sharedMaterial = mat;
            r.shadowCastingMode = UnityEngine.Rendering.ShadowCastingMode.Off;
            r.receiveShadows = false;
            return go;
        }

        // ------------------------------------------------------------------ colour helpers
        /// <summary>Same colour, glowing (alpha encodes emission in the Lit shader).</summary>
        public static Color Glow(Color col, float amount = 1f) { col.a = 1f - Mathf.Clamp01(amount); return col; }
        public static Color Shade(Color col, float k) => new Color(col.r * k, col.g * k, col.b * k, col.a);
        public static Color Mix(Color a, Color b, float k) => Color.Lerp(a, b, k);
    }
}
