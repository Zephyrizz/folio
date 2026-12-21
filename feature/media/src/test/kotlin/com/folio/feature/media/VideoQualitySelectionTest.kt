package com.folio.feature.media

import com.folio.core.network.VideoQualityOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VideoQualitySelectionTest {

    @Test
    fun `selectAutoUpgradeQuality upgrades 720p stream to 1080p from Component_Play_Playinfo`() {
        val url720 = "https://f.video.weibocdn.com/o0/SgSiQw2zlx08D8TjKWcM01041201hFxP0E010.mp4?label=mp4_720p&template=720x1280.24.0&Expires=1797274530&ssig=heDexrtD%2B0"
        val url1080 = "https://f.video.weibocdn.com/o0/bBjtgYzZlx08D8TlSYNO01041202qTk90E010.mp4?label=mp4_1080p&template=1080x1920.24.0&Expires=1797274585&ssig=QBBBKWiURi"
        val url720New = "https://f.video.weibocdn.com/o0/SgSiQw2zlx08D8TjKWcM01041201hFxP0E010.mp4?label=mp4_720p&template=720x1280.24.0&Expires=1797274585&ssig=CZ1pKgt6SG"
        val url480 = "https://f.video.weibocdn.com/o0/7hbf93Uclx08D8TjF7Bu01041200P79w0E010.mp4?label=mp4_hd&template=540x960.24.0"

        val fetched = listOf(
            VideoQualityOption("1080P", url1080),
            VideoQualityOption("720P", url720New),
            VideoQualityOption("480P", url480),
        )

        val upgrade = selectAutoUpgradeQuality(fetched, url720)
        assertEquals(url1080, upgrade?.url)
        assertEquals(0, resolveMatchedQualityIndex(fetched, url1080))
    }

    @Test
    fun `resolveMatchedQualityIndex matches refreshed ssig 720p URL instead of falling back to 1080p index 0`() {
        val old720 = "https://f.video.weibocdn.com/o0/SgSiQw2zlx08D8TjKWcM01041201hFxP0E010.mp4?label=mp4_720p&Expires=100&ssig=old"
        val fetched = listOf(
            VideoQualityOption("1080P", "https://f.video.weibocdn.com/o0/other1080.mp4?label=mp4_1080p"),
            VideoQualityOption("720P", "https://f.video.weibocdn.com/o0/SgSiQw2zlx08D8TjKWcM01041201hFxP0E010.mp4?label=mp4_720p&Expires=200&ssig=new"),
            VideoQualityOption("480P", "https://f.video.weibocdn.com/o0/other480.mp4?label=mp4_hd"),
        )

        assertEquals(1, resolveMatchedQualityIndex(fetched, old720))
        assertEquals("720P", inferQualityLabelFromUrl(old720))
    }

    @Test
    fun `selectAutoUpgradeQuality skips HEVC priority and does not downgrade when already 1080p`() {
        val current1080 = "https://f.video.weibocdn.com/o0/1080.mp4?label=mp4_1080p"
        val qualities = listOf(
            VideoQualityOption("1080P", current1080),
            VideoQualityOption("4K (HEVC)", "https://f.video.weibocdn.com/o0/4k.mp4?label=mp4_2160p"),
            VideoQualityOption("720P", "https://f.video.weibocdn.com/o0/720.mp4?label=mp4_720p"),
        )

        assertNull(selectAutoUpgradeQuality(qualities, current1080))
    }

    @Test
    fun `selectAutoUpgradeQuality picks standard stream when preferHighQuality is false`() {
        val url1080 = "https://f.video.weibocdn.com/o0/1080.mp4?label=mp4_1080p"
        val url720 = "https://f.video.weibocdn.com/o0/720.mp4?label=mp4_720p"
        val url480 = "https://f.video.weibocdn.com/o0/480.mp4?label=mp4_hd"
        val qualities = listOf(
            VideoQualityOption("1080P", url1080),
            VideoQualityOption("720P", url720),
            VideoQualityOption("480P", url480),
        )

        assertEquals(url480, selectAutoUpgradeQuality(qualities, url1080, preferHighQuality = false)?.url)
        assertNull(selectAutoUpgradeQuality(qualities, url480, preferHighQuality = false))
        assertEquals(url480, selectPreferredInitialQualityUrl(qualities, url1080, preferHighQuality = false))
        assertEquals(url1080, selectPreferredInitialQualityUrl(qualities, url1080, preferHighQuality = true))
    }
}
