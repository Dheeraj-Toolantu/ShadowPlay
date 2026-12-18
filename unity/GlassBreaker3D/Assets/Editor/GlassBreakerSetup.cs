#if UNITY_EDITOR
using UnityEditor;
using UnityEditor.Build;
using UnityEditor.SceneManagement;
using UnityEngine;
using UnityEngine.Rendering;

namespace GlassBreaker.EditorTools
{
    /// <summary>
    /// One-click project setup: creates the Main scene, adds it to the build, and fills in the
    /// Android player settings (package name, portrait, API 26+, IL2CPP ARM64, App Bundle).
    /// Runs automatically the first time the project opens; also under the "Glass Breaker" menu.
    /// </summary>
    [InitializeOnLoad]
    public static class GlassBreakerSetup
    {
        const string ScenePath = "Assets/Scenes/Main.unity";

        static GlassBreakerSetup()
        {
            EditorApplication.delayCall += () =>
            {
                if (SessionState.GetBool("gb_setup_checked", false)) return;
                SessionState.SetBool("gb_setup_checked", true);
                if (!System.IO.File.Exists(ScenePath)) Run();
            };
        }

        [MenuItem("Glass Breaker/Set Up Project")]
        public static void Run()
        {
            // Scene: just a camera and a light. Everything else is built by code at runtime.
            if (!System.IO.File.Exists(ScenePath))
            {
                System.IO.Directory.CreateDirectory("Assets/Scenes");
                var scene = EditorSceneManager.NewScene(NewSceneSetup.DefaultGameObjects, NewSceneMode.Single);
                EditorSceneManager.SaveScene(scene, ScenePath);
            }
            EditorBuildSettings.scenes = new[] { new EditorBuildSettingsScene(ScenePath, true) };

            // Player settings
            PlayerSettings.companyName = "Glass Breaker";
            PlayerSettings.productName = "Glass Breaker";
            PlayerSettings.bundleVersion = "1.0.0";
            PlayerSettings.SetApplicationIdentifier(NamedBuildTarget.Android, "com.glassbreaker.game");
            PlayerSettings.SetScriptingBackend(NamedBuildTarget.Android, ScriptingImplementation.IL2CPP);
            PlayerSettings.Android.targetArchitectures = AndroidArchitecture.ARMv7 | AndroidArchitecture.ARM64;
            PlayerSettings.Android.minSdkVersion = AndroidSdkVersions.AndroidApiLevel26;
            PlayerSettings.Android.targetSdkVersion = AndroidSdkVersions.AndroidApiLevelAuto;
            PlayerSettings.defaultInterfaceOrientation = UIOrientation.Portrait;
            PlayerSettings.colorSpace = ColorSpace.Gamma;      // colours are authored in sRGB
            PlayerSettings.SplashScreen.showUnityLogo = false;
            EditorUserBuildSettings.buildAppBundle = true;

            // The game's shaders are for the Built-in Render Pipeline.
            GraphicsSettings.defaultRenderPipeline = null;
            int q = QualitySettings.GetQualityLevel();
            for (int i = 0; i < QualitySettings.names.Length; i++) { QualitySettings.SetQualityLevel(i, false); QualitySettings.renderPipeline = null; }
            QualitySettings.SetQualityLevel(q, false);

            // Legacy input is used for touch and keys: allow it next to the new Input System.
            var ps = AssetDatabase.LoadAllAssetsAtPath("ProjectSettings/ProjectSettings.asset");
            if (ps != null && ps.Length > 0)
            {
                var so = new SerializedObject(ps[0]);
                var input = so.FindProperty("activeInputHandler");
                if (input != null && input.intValue == 1) { input.intValue = 2; so.ApplyModifiedProperties(); Debug.Log("Glass Breaker: input handling set to Both. Restart the editor if asked."); }
            }

            // Keep shaders that are found by name in every build.
            var gs = AssetDatabase.LoadAssetAtPath<GraphicsSettings>("ProjectSettings/GraphicsSettings.asset");
            if (gs != null)
            {
                var so = new SerializedObject(gs);
                var list = so.FindProperty("m_AlwaysIncludedShaders");
                foreach (var name in new[] { "Sprites/Default", "GlassBreaker/Lit", "GlassBreaker/Sky", "GlassBreaker/SkyGlow", "GlassBreaker/Additive", "GlassBreaker/Glass" })
                {
                    var sh = Shader.Find(name);
                    if (sh == null) continue;
                    bool found = false;
                    for (int i = 0; i < list.arraySize; i++) if (list.GetArrayElementAtIndex(i).objectReferenceValue == sh) found = true;
                    if (found) continue;
                    list.InsertArrayElementAtIndex(list.arraySize);
                    list.GetArrayElementAtIndex(list.arraySize - 1).objectReferenceValue = sh;
                }
                so.ApplyModifiedProperties();
            }

            AssetDatabase.SaveAssets();
            EditorSceneManager.OpenScene(ScenePath);
            Debug.Log("Glass Breaker: project set up. Press Play to run the game.");
        }
    }
}
#endif
