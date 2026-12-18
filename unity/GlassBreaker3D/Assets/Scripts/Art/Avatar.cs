using UnityEngine;

namespace GlassBreaker
{
    public enum Pose { Run, Jump, Slide, Idle, Cheer, Crash }

    /// <summary>
    /// Stylised 3D runner built from procedural meshes: hoodie with the triangle emblem on the back,
    /// hood, sunglasses with a glowing lens strip, hair styles, cuffs, sneakers with glowing stripes.
    /// Animated by code (no animation assets): run cycle, jump with a front flip, slide, throw,
    /// hero idle, cheer and crash.
    /// </summary>
    public class Avatar : MonoBehaviour
    {
        public CharDef Def { get; private set; }
        public Pose pose = Pose.Idle;
        /// <summary>0..1 progress through the current jump or slide (set by the runner).</summary>
        public float action;
        /// <summary>Running speed in m/s, drives the stride cadence.</summary>
        public float speed = Tune.BaseSpeed;
        public bool flipThisJump;

        Transform pivot, hips, spine, neck, head, armL, armR, foreL, foreR, thighL, thighR, shinL, shinR, footL, footR;
        float phase, throwT = 1f, crashT, idleT;
        static readonly MB mb = new MB();

        public void Throw() { throwT = 0f; }

        public static Avatar Build(CharDef d, Transform parent)
        {
            var root = new GameObject("Avatar " + d.name);
            root.transform.SetParent(parent, false);
            var a = root.AddComponent<Avatar>();
            a.Def = d;
            a.Make();
            return a;
        }

        Transform Node(string name, Transform parent, Vector3 pos)
        {
            var go = new GameObject(name);
            go.transform.SetParent(parent, false);
            go.transform.localPosition = pos;
            return go.transform;
        }

        void Mesh(Transform t)
        {
            var go = mb.Spawn(t.name + " mesh", t, Mats.Lit);
            go.GetComponent<MeshRenderer>().shadowCastingMode = UnityEngine.Rendering.ShadowCastingMode.On;
            mb.Clear();
        }

        void Make()
        {
            var d = Def;
            Color jk = d.jacket, jd = d.jacketDark, pa = d.pants, sk = d.skin, ac = d.accent, sh = d.shoes, hr = d.hair;
            Color white = new Color(0.95f, 0.95f, 0.97f), black = new Color(0.04f, 0.04f, 0.06f);
            Color skDark = MB.Shade(sk, 0.82f);

            pivot = Node("pivot", transform, new Vector3(0, 0.98f, 0));
            hips = Node("hips", pivot, Vector3.zero);
            mb.Clear();
            mb.Box(new Vector3(0, -0.03f, 0), new Vector3(0.36f, 0.17f, 0.24f), pa);
            mb.Box(new Vector3(0, 0.05f, 0), new Vector3(0.38f, 0.04f, 0.255f), jd);
            mb.Box(new Vector3(0, 0.05f, 0.128f), new Vector3(0.06f, 0.035f, 0.01f), MB.Glow(ac, 0.5f));
            Mesh(hips);

            // ---------------------------------------------------------------- torso (hoodie)
            spine = Node("spine", hips, new Vector3(0, 0.05f, 0));
            mb.Box(new Vector3(0, 0.16f, 0), new Vector3(0.40f, 0.26f, 0.25f), jk);
            mb.Box(new Vector3(0, 0.38f, 0), new Vector3(0.47f, 0.24f, 0.28f), jk);
            mb.Box(new Vector3(0, 0.035f, 0), new Vector3(0.42f, 0.07f, 0.265f), jd);                 // hem band
            mb.Box(new Vector3(0, 0.485f, 0), new Vector3(0.48f, 0.05f, 0.285f), jd);                 // shoulder yoke
            mb.Box(new Vector3(0, 0.14f, 0.13f), new Vector3(0.27f, 0.11f, 0.02f), jd);               // front pocket
            mb.Box(new Vector3(0, 0.3f, 0.142f), new Vector3(0.018f, 0.36f, 0.01f), MB.Shade(white, 0.8f)); // zip
            foreach (int s in new[] { -1, 1 })
            {
                mb.Box(new Vector3(s * 0.236f, 0.36f, 0), new Vector3(0.012f, 0.22f, 0.05f), MB.Glow(ac, 0.35f)); // side stripe
                mb.Cyl(new Vector3(s * 0.06f, 0.36f, 0.14f), 0.008f, 0.12f, 4, white);              // drawstrings
            }
            // triangle emblem on the back (seen while running)
            Vector3 eb = new Vector3(0, 0.37f, -0.142f);
            mb.Tri(eb + new Vector3(-0.11f, -0.08f, 0), eb + new Vector3(0, 0.11f, 0), eb + new Vector3(0.11f, -0.08f, 0), MB.Glow(ac, 0.45f));
            Vector3 eb2 = eb + new Vector3(0, -0.005f, -0.002f);
            mb.Tri(eb2 + new Vector3(-0.05f, -0.045f, 0), eb2 + new Vector3(0, 0.045f, 0), eb2 + new Vector3(0.05f, -0.045f, 0), jd);
            mb.Box(new Vector3(0, 0.2f, -0.13f), new Vector3(0.3f, 0.018f, 0.012f), MB.Glow(ac, 0.3f)); // back stripe
            // hood resting on the back
            mb.Sphere(new Vector3(0, 0.5f, -0.11f), new Vector3(0.19f, 0.11f, 0.11f), 12, jd);
            mb.Sphere(new Vector3(0, 0.49f, -0.1f), new Vector3(0.13f, 0.07f, 0.08f), 10, MB.Shade(jd, 0.6f));
            Mesh(spine);

            // ---------------------------------------------------------------- head
            neck = Node("neck", spine, new Vector3(0, 0.52f, 0));
            mb.Cyl(new Vector3(0, -0.02f, 0), 0.062f, 0.1f, 10, skDark);
            Mesh(neck);
            head = Node("head", neck, new Vector3(0, 0.07f, 0));
            mb.Sphere(new Vector3(0, 0.15f, 0), new Vector3(0.14f, 0.16f, 0.15f), 16, sk);
            mb.Sphere(new Vector3(0, 0.06f, 0.05f), new Vector3(0.1f, 0.06f, 0.09f), 12, sk);           // jaw
            mb.Box(new Vector3(0, 0.12f, 0.155f), new Vector3(0.03f, 0.05f, 0.03f), skDark);            // nose
            mb.Box(new Vector3(0, 0.055f, 0.13f), new Vector3(0.06f, 0.012f, 0.01f), MB.Shade(sk, 0.6f)); // mouth
            foreach (int s in new[] { -1, 1 }) mb.Sphere(new Vector3(s * 0.142f, 0.14f, 0), new Vector3(0.022f, 0.04f, 0.03f), 8, skDark);
            // wraparound sunglasses
            mb.Box(new Vector3(0, 0.175f, 0.138f), new Vector3(0.27f, 0.065f, 0.035f), black);
            mb.Box(new Vector3(0, 0.168f, 0.157f), new Vector3(0.24f, 0.022f, 0.006f), MB.Glow(ac, 0.9f));
            mb.Box(new Vector3(-0.06f, 0.19f, 0.157f), new Vector3(0.05f, 0.01f, 0.005f), MB.Glow(white, 0.8f));
            foreach (int s in new[] { -1, 1 }) mb.Box(new Vector3(s * 0.138f, 0.18f, 0.05f), new Vector3(0.012f, 0.02f, 0.17f), black);
            Hair(hr, ac, white, black, skDark);
            if (d.headband)
            {
                mb.Frustum(new Vector3(0, 0.215f, -0.004f), 0.152f, 0.148f, 0.045f, 18, ac, false);
                mb.Box(new Vector3(0.03f, 0.2f, -0.17f), new Vector3(0.035f, 0.03f, 0.08f), ac);
                mb.Box(new Vector3(-0.02f, 0.18f, -0.19f), new Vector3(0.03f, 0.025f, 0.1f), MB.Shade(ac, 0.8f));
            }
            Mesh(head);

            // ---------------------------------------------------------------- arms
            armL = Arm(-1, jk, jd, ac, sk, out foreL);
            armR = Arm(1, jk, jd, ac, sk, out foreR);

            // ---------------------------------------------------------------- legs
            thighL = Leg(-1, pa, sh, white, ac, out shinL, out footL);
            thighR = Leg(1, pa, sh, white, ac, out shinR, out footR);
        }

        void Hair(Color hr, Color ac, Color white, Color black, Color skDark)
        {
            switch (Def.hairStyle)
            {
                case HairStyle.Short:
                    mb.Sphere(new Vector3(0, 0.205f, -0.012f), new Vector3(0.152f, 0.12f, 0.158f), 14, hr);
                    mb.Box(new Vector3(0, 0.12f, -0.1f), new Vector3(0.25f, 0.12f, 0.08f), hr);
                    break;
                case HairStyle.Spiky:
                    mb.Sphere(new Vector3(0, 0.2f, -0.015f), new Vector3(0.152f, 0.12f, 0.158f), 14, hr);
                    for (int i = 0; i < 7; i++)
                    {
                        float a = (i - 3) * 0.32f;
                        mb.Push(new Vector3(Mathf.Sin(a) * 0.09f, 0.27f, -0.03f + Mathf.Cos(a) * 0.04f), Quaternion.Euler(-55 + Mathf.Abs(i - 3) * 6, 0, -a * 40));
                        mb.Frustum(Vector3.zero, 0.05f, 0f, 0.15f - Mathf.Abs(i - 3) * 0.015f, 6, hr, false);
                        mb.Pop();
                    }
                    break;
                case HairStyle.Long:
                    mb.Sphere(new Vector3(0, 0.205f, -0.01f), new Vector3(0.158f, 0.125f, 0.162f), 14, hr);
                    mb.Box(new Vector3(0, 0.04f, -0.11f), new Vector3(0.28f, 0.32f, 0.09f), hr);
                    foreach (int s in new[] { -1, 1 }) mb.Box(new Vector3(s * 0.13f, 0.07f, 0.02f), new Vector3(0.05f, 0.24f, 0.12f), hr);
                    mb.Box(new Vector3(0.05f, 0.27f, 0.12f), new Vector3(0.16f, 0.05f, 0.06f), hr);         // fringe
                    break;
                case HairStyle.Mohawk:
                    mb.Sphere(new Vector3(0, 0.2f, -0.012f), new Vector3(0.146f, 0.11f, 0.152f), 14, MB.Shade(skDark, 0.7f));
                    for (int i = 0; i < 6; i++)
                    {
                        float z = 0.1f - i * 0.05f;
                        mb.Push(new Vector3(0, 0.27f - i * 0.006f, z), Quaternion.Euler(-20 - i * 8, 0, 0));
                        mb.Box(new Vector3(0, 0.05f, 0), new Vector3(0.04f, 0.12f - Mathf.Abs(i - 2) * 0.01f, 0.045f), MB.Glow(hr, 0.35f));
                        mb.Pop();
                    }
                    break;
                case HairStyle.Helmet:
                    mb.Sphere(new Vector3(0, 0.17f, -0.005f), new Vector3(0.178f, 0.18f, 0.18f), 16, Def.jacket);
                    mb.Box(new Vector3(0, 0.335f, -0.02f), new Vector3(0.05f, 0.03f, 0.3f), Def.accent);
                    mb.Box(new Vector3(0, 0.17f, 0.162f), new Vector3(0.29f, 0.085f, 0.03f), MB.Glow(ac, 0.7f));     // visor
                    foreach (int s in new[] { -1, 1 }) mb.CylX(new Vector3(s * 0.175f, 0.16f, 0), 0.05f, 0.03f, 10, Def.jacketDark, MB.Glow(ac, 0.5f));
                    break;
            }
        }

        Transform Arm(int s, Color jk, Color jd, Color ac, Color sk, out Transform fore)
        {
            var arm = Node(s < 0 ? "armL" : "armR", spine, new Vector3(s * 0.29f, 0.44f, 0));
            mb.Sphere(new Vector3(0, -0.01f, 0), new Vector3(0.09f, 0.085f, 0.09f), 10, jk);
            mb.Frustum(new Vector3(0, -0.31f, 0), 0.062f, 0.078f, 0.31f, 10, jk, false);
            mb.Box(new Vector3(s * 0.074f, -0.15f, 0), new Vector3(0.012f, 0.26f, 0.035f), MB.Glow(ac, 0.35f));
            Mesh(arm);
            fore = Node("fore", arm, new Vector3(0, -0.3f, 0));
            mb.Sphere(Vector3.zero, 0.064f, 8, jk);
            mb.Frustum(new Vector3(0, -0.25f, 0), 0.055f, 0.064f, 0.25f, 10, jk, false);
            mb.Frustum(new Vector3(0, -0.28f, 0), 0.063f, 0.063f, 0.06f, 10, jd, true);
            mb.Frustum(new Vector3(0, -0.262f, 0), 0.066f, 0.066f, 0.014f, 10, MB.Glow(ac, 0.5f), false);
            mb.Sphere(new Vector3(0, -0.34f, 0.01f), new Vector3(0.052f, 0.062f, 0.058f), 10, sk);       // fist
            Mesh(fore);
            return arm;
        }

        Transform Leg(int s, Color pa, Color sh, Color white, Color ac, out Transform shin, out Transform foot)
        {
            var thigh = Node(s < 0 ? "thighL" : "thighR", hips, new Vector3(s * 0.105f, -0.03f, 0));
            mb.Frustum(new Vector3(0, -0.45f, 0), 0.072f, 0.098f, 0.45f, 10, pa, false);
            mb.Box(new Vector3(s * 0.088f, -0.2f, 0), new Vector3(0.01f, 0.3f, 0.03f), MB.Shade(pa, 1.6f));
            Mesh(thigh);
            shin = Node("shin", thigh, new Vector3(0, -0.44f, 0));
            mb.Sphere(Vector3.zero, 0.074f, 8, pa);
            mb.Frustum(new Vector3(0, -0.4f, 0), 0.058f, 0.072f, 0.4f, 10, pa, false);
            mb.Frustum(new Vector3(0, -0.42f, 0), 0.066f, 0.062f, 0.07f, 10, MB.Shade(pa, 0.7f), false);   // cuffed hem
            Mesh(shin);
            foot = Node("foot", shin, new Vector3(0, -0.42f, 0));
            mb.Box(new Vector3(0, -0.035f, 0.05f), new Vector3(0.13f, 0.1f, 0.27f), sh);
            mb.Box(new Vector3(0, 0.01f, -0.04f), new Vector3(0.12f, 0.08f, 0.1f), sh);                   // ankle collar
            mb.Box(new Vector3(0, -0.092f, 0.055f), new Vector3(0.142f, 0.035f, 0.295f), white);          // sole
            mb.Box(new Vector3(0, 0.0f, 0.12f), new Vector3(0.07f, 0.02f, 0.11f), white);                 // laces
            mb.Box(new Vector3(s * 0.067f, -0.045f, 0.04f), new Vector3(0.006f, 0.025f, 0.18f), MB.Glow(ac == sh ? white : ac, 0.6f));
            Mesh(foot);
            return thigh;
        }

        // ================================================================== animation
        struct Rig
        {
            public Vector3 pivotPos, pivot, hips, spine, neck, head, armL, armR, foreL, foreR, thighL, thighR, shinL, shinR, footL, footR;
        }

        Rig cur;
        bool hasCur;

        void Update()
        {
            float dt = Time.deltaTime;
            Rig r = Target(dt);
            if (!hasCur) { cur = r; hasCur = true; }
            float k = (pose == Pose.Run && throwT >= 1f) ? 1f : 1f - Mathf.Exp(-dt * 22f);
            if (pose == Pose.Jump && flipThisJump) k = 1f;
            cur.pivotPos = Vector3.Lerp(cur.pivotPos, r.pivotPos, k);
            Blend(ref cur.pivot, r.pivot, k); Blend(ref cur.hips, r.hips, k); Blend(ref cur.spine, r.spine, k);
            Blend(ref cur.neck, r.neck, k); Blend(ref cur.head, r.head, k);
            Blend(ref cur.armL, r.armL, k); Blend(ref cur.armR, r.armR, k); Blend(ref cur.foreL, r.foreL, k); Blend(ref cur.foreR, r.foreR, k);
            Blend(ref cur.thighL, r.thighL, k); Blend(ref cur.thighR, r.thighR, k); Blend(ref cur.shinL, r.shinL, k); Blend(ref cur.shinR, r.shinR, k);
            Blend(ref cur.footL, r.footL, k); Blend(ref cur.footR, r.footR, k);
            Apply();
        }

        static void Blend(ref Vector3 a, Vector3 b, float k)
        {
            a.x = Mathf.LerpAngle(a.x, b.x, k); a.y = Mathf.LerpAngle(a.y, b.y, k); a.z = Mathf.LerpAngle(a.z, b.z, k);
        }

        void Apply()
        {
            pivot.localPosition = cur.pivotPos;
            pivot.localRotation = Quaternion.Euler(cur.pivot);
            hips.localRotation = Quaternion.Euler(cur.hips);
            spine.localRotation = Quaternion.Euler(cur.spine);
            neck.localRotation = Quaternion.Euler(cur.neck);
            head.localRotation = Quaternion.Euler(cur.head);
            armL.localRotation = Quaternion.Euler(cur.armL); armR.localRotation = Quaternion.Euler(cur.armR);
            foreL.localRotation = Quaternion.Euler(cur.foreL); foreR.localRotation = Quaternion.Euler(cur.foreR);
            thighL.localRotation = Quaternion.Euler(cur.thighL); thighR.localRotation = Quaternion.Euler(cur.thighR);
            shinL.localRotation = Quaternion.Euler(cur.shinL); shinR.localRotation = Quaternion.Euler(cur.shinR);
            footL.localRotation = Quaternion.Euler(cur.footL); footR.localRotation = Quaternion.Euler(cur.footR);
        }

        // Angle conventions: +x on a limb swings it backwards; -x swings it forwards.
        // +x on a shin bends the knee; -x on a forearm bends the elbow. +x on the spine leans forward.
        Rig Target(float dt)
        {
            var r = new Rig { pivotPos = new Vector3(0, 0.98f, 0) };
            switch (pose)
            {
                case Pose.Run:
                {
                    phase += dt * Mathf.PI * 2f * (1.15f + speed * 0.035f);
                    float s = Mathf.Sin(phase), c = Mathf.Cos(phase);
                    r.pivotPos.y = 0.95f + Mathf.Abs(c) * 0.07f;
                    r.hips = new Vector3(0, -s * 7f, 0);
                    r.spine = new Vector3(13f, s * 10f, 0);
                    r.head = new Vector3(-9f, -s * 4f, 0);
                    r.thighL = new Vector3(-50f * s - 6f, 0, 0);
                    r.thighR = new Vector3(50f * s - 6f, 0, 0);
                    r.shinL = new Vector3(14f + 85f * Mathf.Max(0, c) + 25f * Mathf.Max(0, s), 0, 0);
                    r.shinR = new Vector3(14f + 85f * Mathf.Max(0, -c) + 25f * Mathf.Max(0, -s), 0, 0);
                    r.footL = new Vector3(-r.shinL.x * 0.35f + 8f, 0, 0);
                    r.footR = new Vector3(-r.shinR.x * 0.35f + 8f, 0, 0);
                    r.armL = new Vector3(58f * s, 0, -9f);
                    r.armR = new Vector3(-58f * s, 0, 9f);
                    r.foreL = new Vector3(-88f - 18f * s, 0, 0);
                    r.foreR = new Vector3(-88f + 18f * s, 0, 0);
                    break;
                }
                case Pose.Jump:
                {
                    float t = Mathf.Clamp01(action);
                    float tuck = Mathf.Sin(t * Mathf.PI);
                    r.pivotPos.y = 0.98f - tuck * 0.12f;
                    if (flipThisJump) r.pivot = new Vector3(360f * Mathf.SmoothStep(0.08f, 0.9f, t), 0, 0);
                    r.spine = new Vector3(10f + 25f * tuck, 0, 0);
                    r.head = new Vector3(-10f, 0, 0);
                    r.thighL = new Vector3(-30f - 70f * tuck, 0, 0);
                    r.thighR = new Vector3(-10f - 45f * tuck, 0, 0);
                    r.shinL = new Vector3(40f + 80f * tuck, 0, 0);
                    r.shinR = new Vector3(30f + 90f * tuck, 0, 0);
                    r.armL = new Vector3(-40f - 50f * tuck, 0, -35f);
                    r.armR = new Vector3(-40f - 50f * tuck, 0, 35f);
                    r.foreL = new Vector3(-50f, 0, 0);
                    r.foreR = new Vector3(-50f, 0, 0);
                    r.footL = new Vector3(20f, 0, 0); r.footR = new Vector3(20f, 0, 0);
                    break;
                }
                case Pose.Slide:
                {
                    r.pivotPos = new Vector3(0, 0.42f, 0.1f);
                    r.pivot = new Vector3(-68f, 0, 0);
                    r.spine = new Vector3(18f, 0, 0);
                    r.head = new Vector3(40f, 0, 0);
                    r.thighL = new Vector3(-8f, 0, 0);
                    r.thighR = new Vector3(-40f, 0, 0);
                    r.shinL = new Vector3(5f, 0, 0);
                    r.shinR = new Vector3(85f, 0, 0);
                    r.footL = new Vector3(-30f, 0, 0); r.footR = new Vector3(-10f, 0, 0);
                    r.armL = new Vector3(40f, 0, -40f);
                    r.armR = new Vector3(-70f, 0, 30f);
                    r.foreL = new Vector3(-20f, 0, 0); r.foreR = new Vector3(-60f, 0, 0);
                    break;
                }
                case Pose.Idle:
                {
                    idleT += dt;
                    float b = Mathf.Sin(idleT * 2.2f);
                    r.pivotPos.y = 0.97f + b * 0.008f;
                    r.spine = new Vector3(-2f + b * 1.2f, Mathf.Sin(idleT * 0.6f) * 6f, 0);
                    r.head = new Vector3(-4f, Mathf.Sin(idleT * 0.45f + 1f) * 14f, Mathf.Sin(idleT * 0.8f) * 2f);
                    r.thighL = new Vector3(0, 0, -7f); r.thighR = new Vector3(0, 0, 7f);
                    r.footL = new Vector3(0, 0, 7f); r.footR = new Vector3(0, 0, -7f);
                    r.armL = new Vector3(4f, 0, -16f - b * 2f);
                    r.armR = new Vector3(4f, 0, 16f + b * 2f);
                    r.foreL = new Vector3(-22f, 0, 0); r.foreR = new Vector3(-22f, 0, 0);
                    break;
                }
                case Pose.Cheer:
                {
                    idleT += dt;
                    float b = Mathf.Abs(Mathf.Sin(idleT * 6f));
                    r.pivotPos.y = 0.98f + b * 0.12f;
                    r.spine = new Vector3(-8f, 0, 0);
                    r.head = new Vector3(-12f, 0, 0);
                    r.thighL = new Vector3(-10f * b, 0, -8f); r.thighR = new Vector3(0, 0, 8f);
                    r.shinL = new Vector3(25f * b, 0, 0);
                    r.armL = new Vector3(0, 0, -150f + b * 15f);
                    r.armR = new Vector3(0, 0, 150f - b * 15f);
                    r.foreL = new Vector3(-25f, 0, 0); r.foreR = new Vector3(-25f, 0, 0);
                    break;
                }
                case Pose.Crash:
                {
                    crashT = Mathf.Min(1f, crashT + dt * 2.5f);
                    float t = Mathf.SmoothStep(0, 1, crashT);
                    r.pivotPos = new Vector3(0, Mathf.Lerp(0.98f, 0.22f, t), Mathf.Lerp(0, -0.6f, t));
                    r.pivot = new Vector3(-85f * t, 0, 10f * t);
                    r.armL = new Vector3(-60f * t, 0, -70f * t); r.armR = new Vector3(-50f * t, 0, 80f * t);
                    r.thighL = new Vector3(-35f * t, 0, -10f); r.thighR = new Vector3(-10f * t, 0, 12f);
                    r.shinL = new Vector3(40f * t, 0, 0);
                    r.head = new Vector3(25f * t, 0, 0);
                    break;
                }
            }
            if (pose != Pose.Crash) crashT = 0f;

            // overhand throw layered over any pose
            if (throwT < 1f && pose != Pose.Crash)
            {
                throwT += dt / 0.28f;
                float t = Mathf.Clamp01(throwT);
                float wind = Mathf.Sin(t * Mathf.PI);
                r.armR = new Vector3(Mathf.Lerp(-165f, -55f, t), 0, 18f);
                r.foreR = new Vector3(Mathf.Lerp(-70f, -10f, t), 0, 0);
                r.spine += new Vector3(0, -16f * wind, 0);
            }
            return r;
        }

        /// <summary>World position of the right fist (where balls are released).</summary>
        public Vector3 HandR => foreR.TransformPoint(new Vector3(0, -0.34f, 0.01f));
    }
}
