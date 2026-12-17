package com.example.avitomp4converter.sticker

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class SoundStickerEngineInstrumentedTest {

    @Test
    fun createSoundSticker_produces512SquareH264AacWithinFiveSeconds() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val workDir = File(context.cacheDir, "sticker_instrumented_test").apply {
            deleteRecursively()
            mkdirs()
        }

        val sampleVideo = File(workDir, "sample_video_720p.mp4")
        val shortVideo = File(workDir, "short_video_2s.mp4")
        val sampleAudio = File(workDir, "sample_audio.mp3")
        val outCenter = File(workDir, "out_center.mp4")
        val outBlurMix = File(workDir, "out_blur_mix.mp4")
        val outLooped = File(workDir, "out_looped.mp4")

        try {
            // Synthesize 8s 1280x720 test video with sine audio
            val genVid = FFmpegKit.executeWithArguments(
                arrayOf(
                    "-y",
                    "-f", "lavfi", "-i", "testsrc2=size=1280x720:rate=25:duration=8",
                    "-f", "lavfi", "-i", "sine=frequency=440:sample_rate=44100:duration=8",
                    "-c:v", "libx264", "-preset", "ultrafast", "-pix_fmt", "yuv420p",
                    "-c:a", "aac", "-b:a", "96k",
                    sampleVideo.absolutePath
                )
            )
            assertTrue("Sample video generation failed: ${genVid.allLogsAsString}", ReturnCode.isSuccess(genVid.returnCode))

            // Synthesize 2s short video for loop test
            val genShort = FFmpegKit.executeWithArguments(
                arrayOf(
                    "-y",
                    "-f", "lavfi", "-i", "testsrc2=size=640x480:rate=25:duration=2",
                    "-f", "lavfi", "-i", "sine=frequency=330:sample_rate=44100:duration=2",
                    "-c:v", "libx264", "-preset", "ultrafast", "-pix_fmt", "yuv420p",
                    "-c:a", "aac", "-b:a", "96k",
                    shortVideo.absolutePath
                )
            )
            assertTrue("Short video generation failed", ReturnCode.isSuccess(genShort.returnCode))

            // Synthesize 10s MP3 audio file
            val genAud = FFmpegKit.executeWithArguments(
                arrayOf(
                    "-y",
                    "-f", "lavfi", "-i", "sine=frequency=880:sample_rate=44100:duration=10",
                    "-c:a", "libmp3lame", "-b:a", "128k",
                    sampleAudio.absolutePath
                )
            )
            assertTrue("Sample audio generation failed: ${genAud.allLogsAsString}", ReturnCode.isSuccess(genAud.returnCode))

            val engine = SoundStickerEngine()

            // 1. Center crop + selected audio only + 5.0s cap
            val resCenter = engine.createSoundSticker(
                stagedVideo = sampleVideo,
                stagedAudio = sampleAudio,
                stagedOutput = outCenter,
                videoStartSec = 1.0f,
                audioStartSec = 2.0f,
                durationSec = 5.0f,
                cropMode = StickerCropMode.CENTER_CROP,
                audioMode = StickerAudioMode.SELECTED_AUDIO_ONLY,
                videoHasAudio = true,
                loopShortVideo = false,
                videoRemainingSec = 7.0f,
                onProgress = { _, _ -> }
            )
            assertTrue(outCenter.exists() && resCenter.sizeBytes > 8_000L)
            val probeCenter = engine.probeMedia(outCenter)
            assertEquals("512x512", probeCenter.resolution)
            assertEquals("h264", probeCenter.videoCodec)
            assertTrue(probeCenter.hasAudio)
            assertEquals("aac", probeCenter.audioCodec)
            assertTrue("Expected ~5000ms, got ${probeCenter.durationMs}", probeCenter.durationMs in 4200L..5300L)

            // 2. Blur background + audio mix
            val resBlur = engine.createSoundSticker(
                stagedVideo = sampleVideo,
                stagedAudio = sampleAudio,
                stagedOutput = outBlurMix,
                videoStartSec = 0f,
                audioStartSec = 0f,
                durationSec = 4.0f,
                cropMode = StickerCropMode.FIT_BLUR,
                audioMode = StickerAudioMode.MIX_WITH_VIDEO,
                videoHasAudio = true,
                loopShortVideo = false,
                videoRemainingSec = 8.0f,
                onProgress = { _, _ -> }
            )
            assertTrue(outBlurMix.exists() && resBlur.sizeBytes > 8_000L)
            val probeBlur = engine.probeMedia(outBlurMix)
            assertEquals("512x512", probeBlur.resolution)
            assertEquals("h264", probeBlur.videoCodec)
            assertEquals("aac", probeBlur.audioCodec)
            assertTrue("Expected ~4000ms, got ${probeBlur.durationMs}", probeBlur.durationMs in 3400L..4400L)

            // 3. Short 2s video looped to 4.5s
            val resLooped = engine.createSoundSticker(
                stagedVideo = shortVideo,
                stagedAudio = sampleAudio,
                stagedOutput = outLooped,
                videoStartSec = 0f,
                audioStartSec = 0f,
                durationSec = 4.5f,
                cropMode = StickerCropMode.FIT_BLACK,
                audioMode = StickerAudioMode.SELECTED_AUDIO_ONLY,
                videoHasAudio = true,
                loopShortVideo = true,
                videoRemainingSec = 2.0f,
                onProgress = { _, _ -> }
            )
            assertTrue(outLooped.exists() && resLooped.sizeBytes > 8_000L)
            val probeLooped = engine.probeMedia(outLooped)
            assertEquals("512x512", probeLooped.resolution)
            assertEquals("h264", probeLooped.videoCodec)
            assertEquals("aac", probeLooped.audioCodec)
            assertTrue("Expected ~4500ms, got ${probeLooped.durationMs}", probeLooped.durationMs in 3800L..4900L)
        } finally {
            workDir.deleteRecursively()
        }
    }
}
