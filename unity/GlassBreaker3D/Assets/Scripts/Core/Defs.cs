using UnityEngine;

namespace GlassBreaker
{
    /// <summary>Gameplay tuning. World units are metres; +z is forward, +x right, +y up.</summary>
    public static class Tune
    {
        public const float LaneW = 2.4f;
        public const float BaseSpeed = 13.5f;
        public const float MaxSpeedMul = 1.9f;
        public const float SpeedRampDist = 2600f;

        public const float RunnerHX = 0.38f, RunnerHZ = 0.3f, RunnerH = 1.75f, SlideH = 0.8f;
        public const float JumpT = 0.8f, JumpH = 2.3f, SlideT = 0.78f, LaneT = 0.17f;

        public const float FireInterval = 0.11f;
        public const float BallSpeed = 72f;
        public const float TargetRange = 82f;
        public const float ComboWindow = 1.9f;

        public const float ChunkLen = 40f;
        public const int ChunksAhead = 6;
        public const float SpawnAhead = 150f;
        public const float RecenterAt = 1500f;

        public static float LaneX(int lane) => (lane - 1) * LaneW;
    }

    public enum HairStyle { Short, Spiky, Long, Mohawk, Helmet }

    public class CharDef
    {
        public string id, name, desc;
        public int price;
        public Color jacket, jacketDark, pants, hair, skin, accent, shoes;
        public HairStyle hairStyle;
        public bool headband;
    }

    public enum Scenery { City, Temple, Frozen, Space, Bridge }

    public class WorldDef
    {
        public string id, name, desc;
        public int unlockDist;
        public Scenery scenery;
        public Color skyTop, skyMid, skyLow, fog, road, line, neonA, neonB, glass, sun;
        public float sunPitch = 18f, sunYaw = -25f, fogStart = 35f, fogEnd = 175f;
    }

    public static class Catalog
    {
        public static Color C(uint argb) => new Color(((argb >> 16) & 255) / 255f, ((argb >> 8) & 255) / 255f, (argb & 255) / 255f, 1f);

        public static readonly CharDef[] Characters =
        {
            new CharDef { id = "blaze", name = "BLAZE", desc = "Street runner in a red hood. Never stops moving.", price = 0,
                jacket = C(0x2A2A36), jacketDark = C(0x101018), pants = C(0x16161E), hair = C(0x3A2216), skin = C(0xE9B08C),
                accent = C(0xFF2A3A), shoes = C(0xFF2A3A), hairStyle = HairStyle.Spiky, headband = true },
            new CharDef { id = "nova", name = "NOVA", desc = "Cool-headed glass hunter from the neon district.", price = 1500,
                jacket = C(0x29C8FF), jacketDark = C(0x0E6FA8), pants = C(0x262640), hair = C(0xF4F0FF), skin = C(0xF2C6A6),
                accent = C(0xFF3DD8), shoes = C(0x101426), hairStyle = HairStyle.Long },
            new CharDef { id = "rex", name = "REX", desc = "Construction-yard parkour champion.", price = 3000,
                jacket = C(0xFFD02A), jacketDark = C(0xB38600), pants = C(0x3A3F52), hair = C(0x181818), skin = C(0x9A6446),
                accent = C(0xFF4D1F), shoes = C(0xFF4D1F), hairStyle = HairStyle.Short },
            new CharDef { id = "vex", name = "VEX", desc = "Cyberpunk rebel with a plasma launcher.", price = 5000,
                jacket = C(0x8B5CFF), jacketDark = C(0x4B2AB3), pants = C(0x141428), hair = C(0x2BE38A), skin = C(0xE8B898),
                accent = C(0x2BE38A), shoes = C(0x2A2A40), hairStyle = HairStyle.Mohawk },
            new CharDef { id = "kai", name = "KAI", desc = "Armoured legend of the Space Station runs.", price = 8000,
                jacket = C(0xEFF3FF), jacketDark = C(0x8C98B8), pants = C(0x2A3350), hair = C(0x3A2A20), skin = C(0xD9A07E),
                accent = C(0xFFC531), shoes = C(0xFFC531), hairStyle = HairStyle.Helmet },
        };

        public static readonly WorldDef[] Worlds =
        {
            new WorldDef { id = "neon", name = "NEON CITY", desc = "Sunset streets, glowing windows and electric-blue glass.", unlockDist = 0, scenery = Scenery.City,
                skyTop = C(0x1C0B4A), skyMid = C(0x7A2A8E), skyLow = C(0xFF8A4A), fog = C(0x9A5486), road = C(0x34303F), line = C(0xFFB52A),
                neonA = C(0xFFA62A), neonB = C(0x29E6FF), glass = C(0x7FE8FF), sun = C(0xFFB07A), sunPitch = 9f },
            new WorldDef { id = "temple", name = "ANCIENT TEMPLE", desc = "Stone bridges, lanterns and carved jungle walls.", unlockDist = 1000, scenery = Scenery.Temple,
                skyTop = C(0x140A1E), skyMid = C(0x5A2A30), skyLow = C(0xD9783A), fog = C(0x8A4A3A), road = C(0x6A5444), line = C(0xFFC56A),
                neonA = C(0xFFB347), neonB = C(0x2BE38A), glass = C(0x7DFFD8), sun = C(0xFFA060), sunPitch = 12f },
            new WorldDef { id = "frozen", name = "FROZEN ZONE", desc = "Ice roads, snowfall and blue crystal glass.", unlockDist = 2000, scenery = Scenery.Frozen,
                skyTop = C(0x0A1A3A), skyMid = C(0x2A5A9A), skyLow = C(0x9AD8FF), fog = C(0x9AC4E8), road = C(0x7FA2C8), line = C(0xFFFFFF),
                neonA = C(0x8AE8FF), neonB = C(0xB98CFF), glass = C(0xB8F4FF), sun = C(0xDDEEFF), sunPitch = 25f },
            new WorldDef { id = "space", name = "SPACE STATION", desc = "Metal corridors, planets and sci-fi panels.", unlockDist = 3500, scenery = Scenery.Space,
                skyTop = C(0x02030A), skyMid = C(0x0A1030), skyLow = C(0x1A2A5A), fog = C(0x141E40), road = C(0x2A3045), line = C(0xFF7A1A),
                neonA = C(0xFF7A1A), neonB = C(0x29E6FF), glass = C(0x8AFFD0), sun = C(0xA8C0FF), sunPitch = 40f, fogStart = 45f, fogEnd = 190f },
            new WorldDef { id = "bridge", name = "CYBER BRIDGE", desc = "Purple skyline, holograms and a glowing road.", unlockDist = 5000, scenery = Scenery.Bridge,
                skyTop = C(0x0E0420), skyMid = C(0x3A0A5A), skyLow = C(0xB0207A), fog = C(0x5A1A6A), road = C(0x1A1030), line = C(0xFF3DD8),
                neonA = C(0xFF3DD8), neonB = C(0x29E6FF), glass = C(0xFF9AF0), sun = C(0xFF8AD8), sunPitch = 15f },
        };

        public static CharDef Character(string id) { foreach (var c in Characters) if (c.id == id) return c; return Characters[0]; }
        public static WorldDef World(string id) { foreach (var w in Worlds) if (w.id == id) return w; return Worlds[0]; }
        public static int IndexOf(CharDef c) => System.Array.IndexOf(Characters, c);
        public static int IndexOf(WorldDef w) => System.Array.IndexOf(Worlds, w);
    }

    public enum GlassType { Standard, Reinforced, Crystal, Armoured, Boss }

    public static class GlassInfo
    {
        public static float Hp(GlassType t) => t switch { GlassType.Reinforced => 3, GlassType.Crystal => 2, GlassType.Armoured => 5, GlassType.Boss => 8, _ => 1 };
        public static int Score(GlassType t) => t switch { GlassType.Reinforced => 60, GlassType.Crystal => 40, GlassType.Armoured => 120, GlassType.Boss => 400, _ => 25 };
        public static int Coins(GlassType t) => t switch { GlassType.Crystal => 10, GlassType.Boss => 40, _ => 0 };
    }
}
