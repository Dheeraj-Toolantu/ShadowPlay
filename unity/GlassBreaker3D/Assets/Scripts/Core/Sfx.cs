using UnityEngine;

namespace GlassBreaker
{
    /// <summary>Sound effects synthesised at start-up (no audio files), plus a light synth music loop.</summary>
    public class Sfx : MonoBehaviour
    {
        public static Sfx I;
        AudioSource[] voices;
        AudioSource music;
        int next;
        AudioClip shatter, shatterBig, throwC, coin, jump, slide, crash, click, lane, power;
        const int Rate = 44100;
        static System.Random rnd = new System.Random(5);
        static float N() => (float)rnd.NextDouble() * 2f - 1f;

        void Awake()
        {
            I = this;
            voices = new AudioSource[8];
            for (int i = 0; i < voices.Length; i++) { voices[i] = gameObject.AddComponent<AudioSource>(); voices[i].playOnAwake = false; }
            music = gameObject.AddComponent<AudioSource>();
            music.loop = true; music.volume = 0.32f; music.playOnAwake = false;
            shatter = Make("shatter", 0.55f, Shatter(1f));
            shatterBig = Make("shatterBig", 1.1f, Shatter(2.2f));
            throwC = Make("throw", 0.18f, (t, d) => N() * Mathf.Sin(Mathf.PI * t / d) * 0.35f * Hp(t));
            coin = Make("coin", 0.16f, (t, d) => Sq(t < 0.05f ? 1320 : 1760, t) * 0.22f * (1 - t / d));
            jump = Make("jump", 0.22f, (t, d) => Mathf.Sin(2 * Mathf.PI * (300 * t + 900 * t * t)) * 0.3f * (1 - t / d));
            slide = Make("slide", 0.3f, (t, d) => N() * 0.25f * Mathf.Sin(Mathf.PI * t / d) * (0.5f + 0.5f * Mathf.Sin(t * 120)));
            crash = Make("crash", 0.7f, (t, d) => (Mathf.Sin(2 * Mathf.PI * 70 * t * (1 - t)) * 0.7f + N() * 0.5f * Mathf.Exp(-t * 9)) * Mathf.Exp(-t * 4));
            click = Make("click", 0.06f, (t, d) => Mathf.Sin(2 * Mathf.PI * 900 * t) * 0.3f * (1 - t / d));
            lane = Make("lane", 0.12f, (t, d) => N() * 0.12f * Mathf.Sin(Mathf.PI * t / d));
            power = Make("power", 0.5f, (t, d) => Sq(440 * Mathf.Pow(2, Mathf.Floor(t * 10) / 4f), t) * 0.16f * (1 - t / d));
            music.clip = Music();
        }

        System.Func<float, float, float> Shatter(float size)
        {
            float[] pings = new float[14];
            for (int i = 0; i < pings.Length; i++) pings[i] = 2200f + (float)rnd.NextDouble() * 5200f;
            return (t, d) =>
            {
                float noise = N() * Mathf.Exp(-t * 14f / size) * 0.55f * Hp(t);
                float ping = 0;
                for (int i = 0; i < pings.Length; i++)
                {
                    float t0 = i * 0.028f * size;
                    if (t > t0) ping += Mathf.Sin(2 * Mathf.PI * pings[i] * (t - t0)) * Mathf.Exp(-(t - t0) * 22f) * 0.12f;
                }
                float thump = Mathf.Sin(2 * Mathf.PI * 90 * t) * Mathf.Exp(-t * 25f) * 0.4f * size;
                return noise + ping + thump;
            };
        }

        static float prevN;
        static float Hp(float t) { float n = N(); float o = n - prevN * 0.6f; prevN = n; return 0.6f + 0.4f * o; }
        static float Sq(float f, float t) => Mathf.Sin(2 * Mathf.PI * f * t) > 0 ? 1f : -1f;

        static AudioClip Make(string name, float dur, System.Func<float, float, float> f)
        {
            int n = (int)(dur * Rate);
            var data = new float[n];
            for (int i = 0; i < n; i++)
            {
                float t = i / (float)Rate;
                float env = Mathf.Min(1f, i / 80f) * Mathf.Min(1f, (n - i) / 200f);
                data[i] = Mathf.Clamp(f(t, dur) * env, -1f, 1f);
            }
            var clip = AudioClip.Create(name, n, 1, Rate, false);
            clip.SetData(data, 0);
            return clip;
        }

        /// <summary>Eight-bar synthwave loop: bass, arpeggio and a soft kick.</summary>
        static AudioClip Music()
        {
            float bpm = 118f, beat = 60f / bpm;
            int bars = 8, n = (int)(bars * 4 * beat * Rate);
            var data = new float[n];
            int[] roots = { 45, 45, 41, 41, 43, 43, 40, 40 };   // A, F, G, E
            for (int i = 0; i < n; i++)
            {
                float t = i / (float)Rate;
                int b = (int)(t / (4 * beat)) % bars;
                float inBeat = t % beat, eighth = t % (beat * 0.5f), six = t % (beat * 0.25f);
                float root = 440f * Mathf.Pow(2f, (roots[b] - 69) / 12f);
                float bass = Mathf.Sin(2 * Mathf.PI * root * t) * 0.5f + Sq(root, t) * 0.12f;
                bass *= Mathf.Exp(-eighth * 6f) * 0.55f;
                int step = (int)(t / (beat * 0.25f)) % 4;
                float[] arp = { 12, 15, 19, 24 };
                float af = root * Mathf.Pow(2f, (arp[step] + 12) / 12f);
                float lead = (Mathf.Sin(2 * Mathf.PI * af * t) * 0.6f + Sq(af, t) * 0.1f) * Mathf.Exp(-six * 14f) * 0.22f;
                float kick = Mathf.Sin(2 * Mathf.PI * (50f + 120f * Mathf.Exp(-inBeat * 30f)) * inBeat) * Mathf.Exp(-inBeat * 9f) * 0.5f;
                float hat = ((int)(t / (beat * 0.5f)) % 2 == 1) ? N() * Mathf.Exp(-eighth * 60f) * 0.08f : 0f;
                data[i] = Mathf.Clamp((bass + lead + kick + hat) * 0.6f, -1f, 1f);
            }
            var clip = AudioClip.Create("music", n, 1, Rate, false);
            clip.SetData(data, 0);
            return clip;
        }

        void Play(AudioClip c, float vol = 1f, float pitch = 1f)
        {
            if (!Save.Sound || c == null) return;
            var v = voices[next]; next = (next + 1) % voices.Length;
            v.pitch = pitch; v.volume = vol; v.clip = c; v.Play();
        }

        public void Music(bool on)
        {
            if (on && Save.Sound) { if (!music.isPlaying) music.Play(); }
            else music.Stop();
        }

        static float Var() => 0.92f + (float)rnd.NextDouble() * 0.16f;
        public void Shatter(bool big = false) => Play(big ? shatterBig : shatter, 0.9f, Var());
        public void Throw() => Play(throwC, 0.5f, Var() + 0.1f);
        public void Coin() => Play(coin, 0.45f, 1f);
        public void Jump() => Play(jump, 0.5f, Var());
        public void Slide() => Play(slide, 0.5f, Var());
        public void Crash() => Play(crash, 1f, 1f);
        public void Click() => Play(click, 0.6f, 1f);
        public void Lane() => Play(lane, 0.5f, Var());
        public void Power() => Play(power, 0.6f, 1f);
    }
}
