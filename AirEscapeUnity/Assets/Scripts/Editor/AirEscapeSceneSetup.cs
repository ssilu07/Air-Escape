#if UNITY_EDITOR
using UnityEditor;
using UnityEditor.SceneManagement;
using UnityEngine;
using UnityEngine.SceneManagement;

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
    }
}
#endif
