using UnityEngine;

namespace GlassBreaker
{
    /// <summary>Lane movement, jump and slide for the player's avatar, plus its blob shadow and shield bubble.</summary>
    public class Runner : MonoBehaviour
    {
        public Avatar avatar;
        public int lane = 1;
        public float x, y, z;
        float laneFrom, laneT = 1f, jumpT = -1f, slideT = -1f, tilt;
        int jumps;
        Transform shadow, bubble;

        public bool Jumping => jumpT >= 0f;
        public bool Sliding => slideT >= 0f;
        public float Height => Sliding ? Tune.SlideH : Tune.RunnerH;

        public void Init()
        {
            var sh = new GameObject("shadow");
            sh.transform.SetParent(transform.parent, false);
            sh.AddComponent<MeshFilter>().sharedMesh = Props.Halo();
            var r = sh.AddComponent<MeshRenderer>();
            r.sharedMaterial = Mats.Shadow;
            sh.transform.rotation = Quaternion.Euler(90, 0, 0);
            shadow = sh.transform;

            var bb = new GameObject("shield bubble");
            bb.transform.SetParent(transform, false);
            var mb = new MB();
            mb.Sphere(Vector3.zero, 1f, 18, new Color(0.25f, 0.85f, 1f, 0.35f));
            bb.AddComponent<MeshFilter>().sharedMesh = mb.ToMesh("bubble");
            bb.AddComponent<MeshRenderer>().sharedMaterial = Mats.AdditiveTint(new Color(1, 1, 1, 0.5f));
            bb.transform.localPosition = new Vector3(0, 0.95f, 0);
            bb.transform.localScale = new Vector3(1.0f, 1.15f, 1.0f);
            bubble = bb.transform;
            bubble.gameObject.SetActive(false);
        }

        public void SetAvatar(CharDef d)
        {
            if (avatar) Destroy(avatar.gameObject);
            avatar = Avatar.Build(d, transform);
        }

        public void ResetRun(float startZ)
        {
            lane = 1; x = 0; y = 0; z = startZ; laneFrom = 0; laneT = 1f; jumpT = -1f; slideT = -1f; jumps = 0; tilt = 0;
            avatar.pose = Pose.Run;
            transform.position = new Vector3(x, y, z);
            transform.rotation = Quaternion.identity;
        }

        public bool Move(int dir)
        {
            int to = Mathf.Clamp(lane + dir, 0, 2);
            if (to == lane) return false;
            laneFrom = x; lane = to; laneT = 0f;
            return true;
        }

        public bool Jump()
        {
            if (Jumping && jumpT < 0.85f) return false;
            jumpT = 0f; slideT = -1f;
            avatar.flipThisJump = (++jumps % 3) == 0;
            return true;
        }

        public bool Slide()
        {
            if (Jumping) jumpT = Mathf.Max(jumpT, 0.82f);   // fast-fall into the slide
            if (Sliding && slideT < 0.6f) return false;
            slideT = 0f;
            return true;
        }

        public void Tick(float dt, float speed, bool shield)
        {
            z += speed * dt;
            if (laneT < 1f)
            {
                laneT = Mathf.Min(1f, laneT + dt / Tune.LaneT);
                x = Mathf.Lerp(laneFrom, Tune.LaneX(lane), Mathf.SmoothStep(0, 1, laneT));
            }
            y = 0f;
            if (Jumping)
            {
                jumpT += dt / Tune.JumpT;
                if (jumpT >= 1f) jumpT = -1f;
                else y = 4f * jumpT * (1f - jumpT) * Tune.JumpH;
            }
            if (Sliding && !Jumping)
            {
                slideT += dt / Tune.SlideT;
                if (slideT >= 1f) slideT = -1f;
            }
            avatar.speed = speed;
            avatar.pose = Jumping ? Pose.Jump : Sliding ? Pose.Slide : Pose.Run;
            avatar.action = Jumping ? jumpT : Sliding ? slideT : 0f;

            float targetTilt = (Tune.LaneX(lane) - x) * -6f;
            tilt = Mathf.Lerp(tilt, targetTilt, 1f - Mathf.Exp(-dt * 14f));
            transform.position = new Vector3(x, y, z);
            transform.rotation = Quaternion.Euler(0, (Tune.LaneX(lane) - x) * 8f, tilt);
            UpdateShadow();
            bubble.gameObject.SetActive(shield);
            if (shield) bubble.localRotation = Quaternion.Euler(0, Time.time * 90f, 0);
        }

        public void UpdateShadow()
        {
            float s = Mathf.Lerp(1.5f, 0.8f, Mathf.Clamp01(y / Tune.JumpH));
            shadow.position = new Vector3(transform.position.x, 0.03f, transform.position.z + (Sliding ? 0.5f : 0f));
            shadow.localScale = new Vector3(s, s * (Sliding ? 2f : 1.3f), 1f);
        }

        public Bounds Box
        {
            get
            {
                float h = Height;
                return new Bounds(new Vector3(x, y + h * 0.5f, z), new Vector3(Tune.RunnerHX * 2f, h, Tune.RunnerHZ * 2f));
            }
        }

        public void Shift(float dz) { z -= dz; transform.position = new Vector3(x, y, z); UpdateShadow(); }
    }
}
