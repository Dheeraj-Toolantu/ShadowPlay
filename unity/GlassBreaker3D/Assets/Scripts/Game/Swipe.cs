using UnityEngine;

namespace GlassBreaker
{
    public enum Gesture { None, Left, Right, Up, Down, Tap }

    /// <summary>Touch swipes and taps (mouse in the editor), plus keyboard controls.</summary>
    public static class Swipe
    {
        static Vector2 start;
        static float startTime;
        static bool tracking, fired;

        /// <summary>Screen rectangles (pixels, origin bottom-left) where touches are ignored, e.g. the pause button.</summary>
        public static Rect ignore;

        public static Gesture Poll()
        {
            if (Input.GetKeyDown(KeyCode.LeftArrow) || Input.GetKeyDown(KeyCode.A)) return Gesture.Left;
            if (Input.GetKeyDown(KeyCode.RightArrow) || Input.GetKeyDown(KeyCode.D)) return Gesture.Right;
            if (Input.GetKeyDown(KeyCode.UpArrow) || Input.GetKeyDown(KeyCode.W)) return Gesture.Up;
            if (Input.GetKeyDown(KeyCode.DownArrow) || Input.GetKeyDown(KeyCode.S)) return Gesture.Down;
            if (Input.GetKeyDown(KeyCode.Space) || Input.GetKeyDown(KeyCode.Return)) return Gesture.Tap;

            bool down, held, up;
            Vector2 pos;
            if (Input.touchCount > 0)
            {
                var t = Input.GetTouch(0);
                pos = t.position;
                down = t.phase == TouchPhase.Began;
                up = t.phase == TouchPhase.Ended || t.phase == TouchPhase.Canceled;
                held = !down && !up;
            }
            else
            {
                pos = Input.mousePosition;
                down = Input.GetMouseButtonDown(0);
                up = Input.GetMouseButtonUp(0);
                held = Input.GetMouseButton(0) && !down;
            }

            float thresh = Mathf.Max(28f, Mathf.Min(Screen.width, Screen.height) * 0.055f);
            if (down)
            {
                if (ignore.Contains(pos)) { tracking = false; return Gesture.None; }
                start = pos; startTime = Time.unscaledTime; tracking = true; fired = false;
                return Gesture.None;
            }
            if (!tracking) return Gesture.None;
            Vector2 d = pos - start;
            if ((held || up) && !fired && d.magnitude > thresh)
            {
                fired = true;
                if (up) tracking = false;
                if (Mathf.Abs(d.x) > Mathf.Abs(d.y)) return d.x < 0 ? Gesture.Left : Gesture.Right;
                return d.y > 0 ? Gesture.Up : Gesture.Down;
            }
            if (up)
            {
                tracking = false;
                if (!fired && Time.unscaledTime - startTime < 0.35f) return Gesture.Tap;
            }
            return Gesture.None;
        }

        public static void Reset() { tracking = false; fired = false; }
    }
}
