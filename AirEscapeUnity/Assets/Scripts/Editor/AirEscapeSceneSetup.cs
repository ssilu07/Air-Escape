#if UNITY_EDITOR
using System.IO;
using UnityEditor;
using UnityEditor.Build.Reporting;
using UnityEditor.SceneManagement;
using UnityEngine;

namespace AirEscape.Editor
{
    public static class AirEscapeSceneSetup
    {
        [MenuItem("AirEscape/Setup Main Scene")]
        public static void SetupMainScene()
        {
            var scene = EditorSceneManager.NewScene(NewSceneSetup.DefaultGameObjects, NewSceneMode.Single);

            if (Camera.main != null && Camera.main.GetComponent<Engine.GameCamera3D>() == null)
                Camera.main.gameObject.AddComponent<Engine.GameCamera3D>();

            var bootGo = new GameObject("AirEscapeBootstrapper");
            bootGo.AddComponent<AirEscapeBootstrapper>();

            const string scenePath = "Assets/Scenes/Main.unity";
            EditorSceneManager.SaveScene(scene, scenePath);

            EditorBuildSettings.scenes = new[]
            {
                new EditorBuildSettingsScene(scenePath, true)
            };

            AssetDatabase.SaveAssets();
            Debug.Log("[AirEscapeSceneSetup] Main.unity created and added to Build Settings.");
        }

        private static void EnsureResourceMaterials()
        {
            const string dir = "Assets/Resources/Materials";
            if (!Directory.Exists(dir)) Directory.CreateDirectory(dir);

            const string litPath = dir + "/UrpLitTemplate.mat";
            if (AssetDatabase.LoadAssetAtPath<Material>(litPath) == null)
            {
                var litShader = Shader.Find("Universal Render Pipeline/Lit") ?? Shader.Find("Standard");
                AssetDatabase.CreateAsset(new Material(litShader), litPath);
            }

            const string unlitPath = dir + "/UrpUnlitTemplate.mat";
            if (AssetDatabase.LoadAssetAtPath<Material>(unlitPath) == null)
            {
                var unlitShader = Shader.Find("Universal Render Pipeline/Unlit") ?? Shader.Find("Unlit/Color");
                AssetDatabase.CreateAsset(new Material(unlitShader), unlitPath);
            }
            AssetDatabase.SaveAssets();
        }

        [MenuItem("AirEscape/Build WebGL")]
        public static void BuildWebGL()
        {
            EnsureResourceMaterials();
            const string scenePath = "Assets/Scenes/Main.unity";
            if (!File.Exists(scenePath))
            {
                SetupMainScene();
            }

            PlayerSettings.WebGL.compressionFormat = WebGLCompressionFormat.Disabled;
            PlayerSettings.WebGL.decompressionFallback = true;
            PlayerSettings.WebGL.exceptionSupport = WebGLExceptionSupport.ExplicitlyThrownExceptionsOnly;
            PlayerSettings.WebGL.template = "PROJECT:MobileArcade";
            PlayerSettings.defaultWebScreenWidth = 450;
            PlayerSettings.defaultWebScreenHeight = 800;
            PlayerSettings.runInBackground = true;

            string outputDir = Path.Combine(Directory.GetCurrentDirectory(), "Builds", "WebGL");
            Directory.CreateDirectory(outputDir);

            var options = new BuildPlayerOptions
            {
                scenes = new[] { scenePath },
                locationPathName = outputDir,
                target = BuildTarget.WebGL,
                options = BuildOptions.None
            };

            BuildReport report = BuildPipeline.BuildPlayer(options);
            if (report.summary.result == BuildResult.Succeeded)
            {
                Debug.Log($"[AirEscapeSceneSetup] WebGL Build SUCCEEDED: {outputDir} ({report.summary.totalSize} bytes)");
            }
            else
            {
                Debug.LogError($"[AirEscapeSceneSetup] WebGL Build FAILED: {report.summary.result} (Errors: {report.summary.totalErrors})");
                EditorApplication.Exit(1);
            }
        }
    }
}
#endif
