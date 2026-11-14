# Pose models

Official Google MediaPipe Pose Landmarker models (BlazePose GHUM 3D, 33 landmarks), unmodified.
Run fully on-device via `com.google.mediapipe:tasks-vision` (LIVE_STREAM mode).
They must stay **uncompressed** in the APK (`androidResources.noCompress += "task"`).

| File | Source | SHA-256 |
|---|---|---|
| `pose_landmarker_full.task` (default, ~9.4 MB) | https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_full/float16/latest/pose_landmarker_full.task | `4eaa5eb7a98365221087693fcc286334cf0858e2eb6e15b506aa4a7ecdcec4ad` |
| `pose_landmarker_lite.task` (adaptive/low-power, ~5.8 MB) | https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_lite/float16/latest/pose_landmarker_lite.task | `59929e1d1ee95287735ddd833b19cf4ac46d29bc7afddbbf6753c459690d574a` |

Downloaded 2026-11-13.

License: Apache License 2.0 (MediaPipe solutions/models,
https://github.com/google-ai-edge/mediapipe/blob/master/LICENSE). Model card:
https://storage.googleapis.com/mediapipe-assets/Model%20Card%20BlazePose%20GHUM%203D.pdf
