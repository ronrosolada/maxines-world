package com.maxinesworld.featurelessonplayer

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class VideoSubtitlePathTest {
    @Test
    fun `sidecar subtitle sits beside the video with an en srt suffix`() {
        val video = File("/data/user/0/app/files/maxines-media/kids-colors.mp4")

        assertEquals(
            File("/data/user/0/app/files/maxines-media/kids-colors.en.srt"),
            subtitleFileFor(video),
        )
    }

    @Test
    fun `subtitle derivation keeps dots that belong to parent directories`() {
        val video = File("/data/user/0/app.with.dot/files/maxines-media/kids-colors.mp4")

        assertEquals(
            File("/data/user/0/app.with.dot/files/maxines-media/kids-colors.en.srt"),
            subtitleFileFor(video),
        )
    }
}