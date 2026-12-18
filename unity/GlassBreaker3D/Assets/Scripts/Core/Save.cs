using UnityEngine;

namespace GlassBreaker
{
    /// <summary>Progress kept on the device with PlayerPrefs. Nothing leaves the phone.</summary>
    public static class Save
    {
        public static int Coins { get => PlayerPrefs.GetInt("coins", 0); set { PlayerPrefs.SetInt("coins", value); PlayerPrefs.Save(); } }
        public static int BestScore { get => PlayerPrefs.GetInt("best", 0); set { PlayerPrefs.SetInt("best", value); PlayerPrefs.Save(); } }
        public static int BestDist { get => PlayerPrefs.GetInt("bestDist", 0); set { PlayerPrefs.SetInt("bestDist", value); PlayerPrefs.Save(); } }
        public static string CharId { get => PlayerPrefs.GetString("char", "blaze"); set { PlayerPrefs.SetString("char", value); PlayerPrefs.Save(); } }
        public static string WorldId { get => PlayerPrefs.GetString("world", "neon"); set { PlayerPrefs.SetString("world", value); PlayerPrefs.Save(); } }
        public static bool Sound { get => PlayerPrefs.GetInt("sound", 1) == 1; set { PlayerPrefs.SetInt("sound", value ? 1 : 0); PlayerPrefs.Save(); } }
        public static bool TutorialDone { get => PlayerPrefs.GetInt("tut", 0) == 1; set { PlayerPrefs.SetInt("tut", value ? 1 : 0); PlayerPrefs.Save(); } }

        public static bool Owns(CharDef c) => c.price == 0 || PlayerPrefs.GetInt("own_" + c.id, 0) == 1;
        public static void Own(CharDef c) { PlayerPrefs.SetInt("own_" + c.id, 1); PlayerPrefs.Save(); }
        public static bool Unlocked(WorldDef w) => BestDist >= w.unlockDist;
    }
}
