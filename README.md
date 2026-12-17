# Gate 21 / 0.2.0 beta

Offline Camera2 app for OPPO F21s Pro 5G and Redmi 13 5G. Android 10+. A single APK queries the device at runtime. Hardware validation is pending on both models.

## Shoot

- Allow camera access. Microphone permission is optional. Use the mode button to switch between photo and video. Rotate the phone before capture. The controls stay in portrait.
- Choose Presets for maximum detail JPEG, clean video, software Log, Amber, or compact recording. Use Clean for the direct video path with the lowest processing overhead.
- Swipe the look strip. Amber warms highlights, Coast cools shadows, Portra softens contrast, Chrome increases saturation, Jade shifts shadows toward green, Silver is monochrome, and Dusk leans purple. Controls adjusts creative LUT strength. Log is video-only and fixed at full strength.
- Tap the preview to request focus and metering on supported lenses. Choose ISO to enable shutter adjustment. Auto ISO restores exposure compensation. The requested shutter is bounded by frame duration in video. The top overlay shows reported ISO, shutter and focal length plus requested zoom.
- Controls also contains available sizes, bitrate, codec, frame-rate targets, white balance, focus, stabilization, torch, thirds, frame guides, a sampled luma histogram and a photo timer. Frame guides and scopes are preview-only. Volume keys trigger capture by default.
- While recording, the mode button pauses and resumes. Stop finalizes the clip. Leaving the app ends recording. The app checks free space before and during recording.
- Gallery shows accessible captures in DCIM/Gate21. Tap a tile for a system viewer or hold Gallery to open the last saved item. JPEG with a creative look keeps the original and exports a second JPEG. The copy uses at most 16 MP and can be smaller to respect the memory budget. Wait for export before another graded shot. RAW DNG, when available, bypasses LUTs.

## Sensor access

Camera Info lists Android camera output sizes for the current lens. Lens cycles through public camera IDs. Maximum detail checks regular JPEG, high resolution JPEG and Android 12+ maximum pixel mode streams. An unsupported high-resolution capture may switch to regular JPEG. Retry the shot after a failure. The OEM 64 MP and 108 MP modes may be private.

Sensor aspect under Resolution appears for stream shapes within 0.025 of the active-array ratio. It chooses the largest matching shape. Set zoom to 1× and turn off stabilization for the widest candidate framing. This does not prove full sensor readout. Video dimensions are filtered by the encoder and additionally by texture support when grading. FPS and bitrate are requests. A rejected recording setup can retry AVC at up to 1080p with a 30 fps target. Preview failure can reset controls and looks. Check the active settings after fallback.

## Color

The build generates eight 33×33×33 RGB tables with red varying fastest within each blue slice. Both the GPU shader and JPEG exporter interpolate between samples. The video encodes the selected look. Software Log remaps each normalized processed channel x to 0.09 + 0.82 × log(1 + 63 × x^2.2) / log(64). The companion Gate21-to-SDR.cube approximates the inverse in editors supporting 1D LUTs. This SDR workflow cannot recover clipped detail. Native sensor Log, RAW video, 10-bit recording and 4K are not implied.

## Build and validation

Use JDK 17, Python 3, zip, Android SDK platform 35 and Build Tools 35.0.0. Set ANDROID_HOME and run `bash build.sh`. Output is build/Gate21.apk. The development keystore stays local. Fresh CI builds use different test keys and cannot update builds signed elsewhere. Use a protected stable release key for distribution.

On Linux with Mesa EGL and GLES installed, run `python3 tests/verify.py` after building. This validates archive contents, compiles and links the external texture shader, and checks synthetic color readbacks through a 2D test sampler. It does not exercise the camera HAL or hardware encoder.

Before release, on each physical device, test permission denial, every public lens, preview orientation, switching looks, JPEG dimensions and rotation, RAW where offered, audio sync across pause/resume and a sustained thermal recording. Check recovery after interruption, repeated open/close, and a low-storage stop. Compare actual crop against a tripod still and inspect saved media in a separate viewer. Record the Camera Info report and build version with any failure.
