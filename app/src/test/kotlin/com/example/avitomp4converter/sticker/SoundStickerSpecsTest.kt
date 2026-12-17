package com.example.avitomp4converter.sticker

import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertFalse
import junit.framework.TestCase.assertTrue
import org.junit.Test

class SoundStickerSpecsTest {

    @Test
    fun maxAllowedDuration_enforcesFiveSecondHardCap() {
        val maxDur = SoundStickerSpecs.maxAllowedDurationSec(
            videoDurationMs = 30_000L,
            videoStartSec = 0f,
            audioDurationMs = 25_000L,
            audioStartSec = 0f,
            loopShortVideo = true
        )
        assertEquals(5.0f, maxDur, 0.01f)
    }

    @Test
    fun clampDuration_enforcesMinAndAudioShorterThanFiveSeconds() {
        val minClamped = SoundStickerSpecs.clampDurationSec(
            requestedDurationSec = 0.1f,
            videoDurationMs = 15_000L,
            videoStartSec = 0f,
            audioDurationMs = 15_000L,
            audioStartSec = 0f,
            loopShortVideo = true
        )
        assertEquals(0.5f, minClamped, 0.01f)

        val audioCapped = SoundStickerSpecs.clampDurationSec(
            requestedDurationSec = 5.0f,
            videoDurationMs = 15_000L,
            videoStartSec = 0f,
            audioDurationMs = 2_500L,
            audioStartSec = 0f,
            loopShortVideo = true
        )
        assertEquals(2.5f, audioCapped, 0.01f)
    }

    @Test
    fun clampDuration_respectsLoopShortVideoFlag() {
        val withoutLoop = SoundStickerSpecs.clampDurationSec(
            requestedDurationSec = 5.0f,
            videoDurationMs = 2_000L,
            videoStartSec = 0f,
            audioDurationMs = 10_000L,
            audioStartSec = 0f,
            loopShortVideo = false
        )
        assertEquals(2.0f, withoutLoop, 0.01f)

        val withLoop = SoundStickerSpecs.clampDurationSec(
            requestedDurationSec = 5.0f,
            videoDurationMs = 2_000L,
            videoStartSec = 0f,
            audioDurationMs = 10_000L,
            audioStartSec = 0f,
            loopShortVideo = true
        )
        assertEquals(5.0f, withLoop, 0.01f)
    }

    @Test
    fun maxStartSec_leavesRoomForMinimumClip() {
        assertEquals(0f, SoundStickerSpecs.maxStartSec(0L), 0.01f)
        assertEquals(0f, SoundStickerSpecs.maxStartSec(400L), 0.01f)
        assertEquals(9.5f, SoundStickerSpecs.maxStartSec(10_000L), 0.01f)
        assertEquals(4.5f, SoundStickerSpecs.clampStartSec(10_000L, 4.5f), 0.01f)
        assertEquals(9.5f, SoundStickerSpecs.clampStartSec(10_000L, 20f), 0.01f)
    }

    @Test
    fun buildOutputFileName_sanitizesAndPreservesMp4Extension() {
        val name = SoundStickerSpecs.buildOutputFileName("funny:clip 1.mov", "laugh/sound*.mp3")
        assertTrue(name.startsWith("wa_sticker_"))
        assertTrue(name.endsWith(".mp4"))
        assertFalse(name.contains(':'))
        assertFalse(name.contains('*'))
        assertFalse(name.contains('/'))
    }

    @Test
    fun buildFfmpegArguments_generatesValidArgsForCropModesAndMix() {
        val centerArgs = SoundStickerSpecs.buildFfmpegArguments(
            videoPath = "/tmp/vid.mp4",
            audioPath = "/tmp/aud.mp3",
            outputPath = "/tmp/out.mp4",
            videoStartSec = 1.5f,
            audioStartSec = 2.0f,
            durationSec = 4.5f,
            cropMode = StickerCropMode.CENTER_CROP,
            audioMode = StickerAudioMode.SELECTED_AUDIO_ONLY,
            videoHasAudio = true,
            loopShortVideo = false,
            videoRemainingSec = 10.0f
        ).toList()

        assertFalse(centerArgs.contains("-stream_loop"))
        val filterIdx = centerArgs.indexOf("-filter_complex")
        assertTrue(filterIdx >= 0)
        val filter = centerArgs[filterIdx + 1]
        assertTrue(filter.contains("crop=512:512"))
        assertTrue(filter.contains("[1:a]atrim=0:4.50"))
        assertFalse(filter.contains("amix="))

        val blurMixLoopedArgs = SoundStickerSpecs.buildFfmpegArguments(
            videoPath = "/tmp/short.mp4",
            audioPath = "/tmp/aud.mp3",
            outputPath = "/tmp/out2.mp4",
            videoStartSec = 0f,
            audioStartSec = 0f,
            durationSec = 8.0f, // must be clamped to 5.00
            cropMode = StickerCropMode.FIT_BLUR,
            audioMode = StickerAudioMode.MIX_WITH_VIDEO,
            videoHasAudio = true,
            loopShortVideo = true,
            videoRemainingSec = 1.8f
        ).toList()

        assertTrue(blurMixLoopedArgs.contains("-stream_loop"))
        val tIdx = blurMixLoopedArgs.lastIndexOf("-t")
        assertEquals("5.00", blurMixLoopedArgs[tIdx + 1])
        val blurFilter = blurMixLoopedArgs[blurMixLoopedArgs.indexOf("-filter_complex") + 1]
        assertTrue(blurFilter.contains("boxblur=16:2"))
        assertTrue(blurFilter.contains("amix=inputs=2"))

        val blackNoAudioArgs = SoundStickerSpecs.buildFfmpegArguments(
            videoPath = "/tmp/silent.mp4",
            audioPath = "/tmp/aud.mp3",
            outputPath = "/tmp/out3.mp4",
            videoStartSec = 0f,
            audioStartSec = 0f,
            durationSec = 3.0f,
            cropMode = StickerCropMode.FIT_BLACK,
            audioMode = StickerAudioMode.MIX_WITH_VIDEO,
            videoHasAudio = false,
            loopShortVideo = true,
            videoRemainingSec = 6.0f
        ).toList()

        val blackFilter = blackNoAudioArgs[blackNoAudioArgs.indexOf("-filter_complex") + 1]
        assertTrue(blackFilter.contains("pad=512:512"))
        assertFalse(blackFilter.contains("amix="))
    }
}
