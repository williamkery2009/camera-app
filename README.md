# Gate 21

An experimental Camera2 app for the OPPO F21s Pro 5G. Android 10 or newer. No account, network permission or storage permission. Captures go to DCIM/Gate21. The microphone is optional. The portrait interface uses orientation metadata for landscape captures. Rotate before pressing the shutter.

## First shoot

1. Open Camera Info and copy the report for each lens. Lens cycles through IDs that Android makes public.
2. Start with Direct AVC, Auto bitrate and 30 fps. Tap the red shutter to start, then Stop. Check framing, sound and motion in Last Shot. Pausing the app ends recording.
3. Controls → Resolution defaults to the largest listed pixel count after encoder size filtering. Sensor aspect appears only for a matching shape within 0.025 of the active width/height ratio. It picks the largest matching size. Leave stabilization off and digital zoom at 1× for the widest framing. Compare the recorded field of view against a still on a tripod. This cannot prove full sensor readout or bypass vendor crops.
4. For grading, turn on Software Log and check Resolution again. Preview stays standard. Import Gate21-to-SDR.cube as a 1D LUT in a compatible editor for a starting point. Use Direct for normal playback or to avoid extra GPU processing.
5. Tap Video to switch to Photo. JPEG quality requests 100. RAW DNG replaces JPEG when selected on a compatible camera. Android may expose only binned sizes. There is no forced 64 MP mode, artificial upscaling or vendor night processing.

## Controls and limits

Controls depend on the camera. Pick manual ISO to expose shutter speed. Auto ISO restores automatic exposure and compensation. Video shutter duration is limited to one frame. FPS is a target, and actual frame delivery depends on light, camera, heat and encoder. The sizes are advertised candidates. A failed recording setup retries once with AVC, automatic bitrate, 30 fps target and up to 1080p when available. This changes saved settings. Choose a smaller resolution if needed. A failed preview can reset camera controls. Frame guides and thirds are preview only. An approximate preview label indicates a stream aspect mismatch.

Software Log maps each normalized processed SDR channel x to 0.09 + 0.82 × log(1 + 63 × x^2.2) / log(64). The supplied LUT inverts this approximation before compression losses. This is an 8-bit SDR workflow. It adds no dynamic range, cannot recover clipping and may show banding. No native OPPO Log, RAW video or 10-bit HDR is claimed.

## Build and verification

Install JDK 17, Android SDK platform 35, Build Tools 35.0.0 and zip. Set ANDROID_HOME and run `bash build.sh`. Output is `build/Gate21.apk`. The build creates a local test signing key. Each fresh CI runner has a different key. Android requires the same key for in-place updates. Keep a private key for your own builds and never commit it.

Before relying on the app, test a short clip in each mode on the actual phone, verify landscape rotation, compare audio sync and inspect JPEG/DNG dimensions in Gallery. Test low light, interrupted recording, denied microphone permission and reopening the camera. No physical OPPO tests have been performed.
