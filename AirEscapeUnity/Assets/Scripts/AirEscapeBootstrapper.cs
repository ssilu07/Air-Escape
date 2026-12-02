using AirEscape.Engine;
using AirEscape.UI;
using UnityEngine;

namespace AirEscape
{
    /// <summary>
    /// Entry-point bootstrapper attached to the Main scene.
    /// Spawns GameOrchestrator3D and UIManager3D automatically if not present.
    /// </summary>
    public class AirEscapeBootstrapper : MonoBehaviour
    {
        private void Awake()
        {
            Application.targetFrameRate = 60;
            if (FindFirstObjectByType<GameOrchestrator3D>() == null)
                new GameObject("GameOrchestrator3D").AddComponent<GameOrchestrator3D>();
            if (FindFirstObjectByType<UIManager3D>() == null)
                new GameObject("UIManager3D").AddComponent<UIManager3D>();
        }
    }
}
