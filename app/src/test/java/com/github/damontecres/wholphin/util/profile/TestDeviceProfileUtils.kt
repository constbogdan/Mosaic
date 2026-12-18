package com.github.damontecres.wholphin.util.profile

import com.github.damontecres.wholphin.preferences.AssPlaybackMode
import com.github.damontecres.wholphin.preferences.PlaybackOverrides
import io.mockk.every
import io.mockk.mockk
import org.jellyfin.sdk.model.api.CodecType
import org.jellyfin.sdk.model.api.DeviceProfile
import org.jellyfin.sdk.model.api.ProfileConditionValue
import org.junit.Assert
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Verifies that forceEnabledHdr/forceDisabledHdr correctly override the device's own
 * codec-capability detection when building the unsupported video range type list.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [30])
class TestDeviceProfileUtils {
    private fun unsupportedRangeTypes(
        profile: DeviceProfile,
        codec: String,
    ): Set<String> =
        profile.codecProfiles
            .filter { it.type == CodecType.VIDEO && it.codec == codec }
            .firstNotNullOf { codecProfile ->
                codecProfile.applyConditions.firstOrNull { it.property == ProfileConditionValue.VIDEO_RANGE_TYPE }?.value
            }.split("|")
            .toSet()

    private fun buildProfile(
        mediaTest: MediaCodecCapabilitiesTest,
        jellyfinTenEleven: Boolean = false,
        decodeAv1: Boolean = false,
        forceEnabledHdr: Set<String> = emptySet(),
        forceDisabledHdr: Set<String> = emptySet(),
        directPlayInvalidDolbyVision: Boolean = false,
        avcLevel: Int = 0,
        hevcLevel: Int = 0,
    ): DeviceProfile =
        createDeviceProfile(
            mediaTest = mediaTest,
            maxBitrate = 100_000_000,
            overrides =
                PlaybackOverrides
                    .newBuilder()
                    .apply {
                        ac3Supported = true
                        downmixStereo = false
                        assPlaybackMode = AssPlaybackMode.ASS_LIBASS
                        directPlayPgs = true
                        this.decodeAv1 = decodeAv1
                        maxResolution = 0
                        this.avcLevel = avcLevel
                        this.hevcLevel = hevcLevel
                    }.build(),
            jellyfinTenEleven = jellyfinTenEleven,
            preferAc3ForSurround = false,
            forceEnabledHdr = forceEnabledHdr,
            forceDisabledHdr = forceDisabledHdr,
            directPlayInvalidDolbyVision = directPlayInvalidDolbyVision,
        )

    private fun videoLevels(
        profile: DeviceProfile,
        codec: String,
    ): Set<String?> =
        profile.codecProfiles
            .filter { it.type == CodecType.VIDEO && it.codec == codec }
            .flatMap { it.conditions }
            .filter { it.property == ProfileConditionValue.VIDEO_LEVEL }
            .map { it.value }
            .toSet()

    @Test
    fun `codec overrides are independent and invalid values fall back to detection`() {
        val mediaTest = mockk<MediaCodecCapabilitiesTest>(relaxed = true)
        every { mediaTest.supportsAVC() } returns true
        every { mediaTest.supportsHevc() } returns true
        every { mediaTest.getAVCMainLevel() } returns 41
        every { mediaTest.getAVCHigh10Level() } returns 41
        every { mediaTest.getHevcMainLevel() } returns 123
        every { mediaTest.getHevcMain10Level() } returns 123
        val automatic = buildProfile(mediaTest)
        val overrides = buildProfile(mediaTest, avcLevel = 51, hevcLevel = 150)
        val invalid = buildProfile(mediaTest, avcLevel = -1, hevcLevel = -1)
        Assert.assertEquals(videoLevels(automatic, Codec.Video.H264), videoLevels(invalid, Codec.Video.H264))
        Assert.assertEquals(videoLevels(automatic, Codec.Video.HEVC), videoLevels(invalid, Codec.Video.HEVC))
        Assert.assertTrue(videoLevels(overrides, Codec.Video.H264).contains("51"))
        Assert.assertTrue(videoLevels(overrides, Codec.Video.HEVC).contains("150"))
        val avcOnly = buildProfile(mediaTest, avcLevel = 51)
        Assert.assertEquals(videoLevels(automatic, Codec.Video.HEVC), videoLevels(avcOnly, Codec.Video.HEVC))
        val hevcOnly = buildProfile(mediaTest, hevcLevel = 150)
        Assert.assertEquals(videoLevels(automatic, Codec.Video.H264), videoLevels(hevcOnly, Codec.Video.H264))
    }

    @Test
    fun `Test DOVIInvalid direct play option with HEVC Dolby Vision decoder`() {
        val mediaTest = mockk<MediaCodecCapabilitiesTest>(relaxed = true)
        every { mediaTest.supportsHevcDolbyVision() } returns true

        val off = buildProfile(mediaTest, jellyfinTenEleven = true)
        Assert.assertTrue(unsupportedRangeTypes(off, Codec.Video.HEVC).contains(WholphinVideoRangeType.DOVI_INVALID.serialName))

        val on = buildProfile(mediaTest, jellyfinTenEleven = true, directPlayInvalidDolbyVision = true)
        Assert.assertFalse(unsupportedRangeTypes(on, Codec.Video.HEVC).contains(WholphinVideoRangeType.DOVI_INVALID.serialName))
    }

    @Test
    fun `Test DOVIInvalid direct play option ignored without HEVC Dolby Vision decoder`() {
        val mediaTest = mockk<MediaCodecCapabilitiesTest>(relaxed = true)
        every { mediaTest.supportsHevcDolbyVision() } returns false

        val profile = buildProfile(mediaTest, jellyfinTenEleven = true, directPlayInvalidDolbyVision = true)
        Assert.assertTrue(unsupportedRangeTypes(profile, Codec.Video.HEVC).contains(WholphinVideoRangeType.DOVI_INVALID.serialName))
    }

    @Test
    fun `invalid Dolby Vision for AV1 requires both opt in and device support`() {
        val mediaTest = mockk<MediaCodecCapabilitiesTest>(relaxed = true)
        every { mediaTest.supportsAV1DolbyVision() } returns true
        val off = buildProfile(mediaTest, jellyfinTenEleven = true)
        val on = buildProfile(mediaTest, jellyfinTenEleven = true, directPlayInvalidDolbyVision = true)
        Assert.assertTrue(unsupportedRangeTypes(off, Codec.Video.AV1).contains(WholphinVideoRangeType.DOVI_INVALID.serialName))
        Assert.assertFalse(unsupportedRangeTypes(on, Codec.Video.AV1).contains(WholphinVideoRangeType.DOVI_INVALID.serialName))
        every { mediaTest.supportsAV1DolbyVision() } returns false
        val unsupported = buildProfile(mediaTest, jellyfinTenEleven = true, directPlayInvalidDolbyVision = true)
        Assert.assertTrue(unsupportedRangeTypes(unsupported, Codec.Video.AV1).contains(WholphinVideoRangeType.DOVI_INVALID.serialName))
    }

    @Test
    fun `Test HEVC Profile 7 unsupported when device does not support it`() {
        val mediaTest = mockk<MediaCodecCapabilitiesTest>(relaxed = true)
        every { mediaTest.supportsHevcDolbyVisionEL() } returns false
        every { mediaTest.supportsHevcDolbyVision() } returns true
        every { mediaTest.supportsHevcHDR10Plus() } returns true

        val profile = buildProfile(mediaTest, jellyfinTenEleven = true)
        Assert.assertTrue(unsupportedRangeTypes(profile, Codec.Video.HEVC).contains(WholphinVideoRangeType.DOVI_WITH_EL.serialName))
    }

    @Test
    fun `Test force enable overrides HEVC Profile 7 device support check`() {
        val mediaTest = mockk<MediaCodecCapabilitiesTest>(relaxed = true)
        every { mediaTest.supportsHevcDolbyVisionEL() } returns false
        every { mediaTest.supportsHevcDolbyVision() } returns true
        every { mediaTest.supportsHevcHDR10Plus() } returns true

        val profile =
            buildProfile(
                mediaTest,
                jellyfinTenEleven = true,
                forceEnabledHdr =
                    setOf(
                        WholphinVideoRangeType.DOVI_WITH_EL.serialName,
                        WholphinVideoRangeType.DOVI_WITH_EL_HDR10_PLUS.serialName,
                    ),
            )
        Assert.assertFalse(unsupportedRangeTypes(profile, Codec.Video.HEVC).contains(WholphinVideoRangeType.DOVI_WITH_EL.serialName))
    }

    @Test
    fun `Test force disable overrides HEVC Profile 7 device support check`() {
        val mediaTest = mockk<MediaCodecCapabilitiesTest>(relaxed = true)
        every { mediaTest.supportsHevcDolbyVisionEL() } returns true
        every { mediaTest.supportsHevcDolbyVision() } returns true
        every { mediaTest.supportsHevcHDR10Plus() } returns true

        val profile =
            buildProfile(
                mediaTest,
                jellyfinTenEleven = true,
                forceDisabledHdr =
                    setOf(
                        WholphinVideoRangeType.DOVI_WITH_EL.serialName,
                        WholphinVideoRangeType.DOVI_WITH_EL_HDR10_PLUS.serialName,
                    ),
            )
        Assert.assertTrue(unsupportedRangeTypes(profile, Codec.Video.HEVC).contains(WholphinVideoRangeType.DOVI_WITH_EL.serialName))
    }

    @Test
    fun `Test AV1 Profile 5 unsupported when device does not support it`() {
        val mediaTest = mockk<MediaCodecCapabilitiesTest>(relaxed = true)
        every { mediaTest.supportsAV1DolbyVision() } returns false

        val profile = buildProfile(mediaTest, decodeAv1 = false)
        Assert.assertTrue(unsupportedRangeTypes(profile, Codec.Video.AV1).contains(WholphinVideoRangeType.DOVI.serialName))
    }

    @Test
    fun `Test force enable overrides AV1 Profile 5 device support check`() {
        val mediaTest = mockk<MediaCodecCapabilitiesTest>(relaxed = true)
        every { mediaTest.supportsAV1DolbyVision() } returns false

        val profile =
            buildProfile(
                mediaTest,
                decodeAv1 = false,
                forceEnabledHdr = setOf(WholphinVideoRangeType.DOVI.serialName),
            )
        Assert.assertFalse(unsupportedRangeTypes(profile, Codec.Video.AV1).contains(WholphinVideoRangeType.DOVI.serialName))
    }

    @Test
    fun `Test force disable overrides AV1 Profile 5 device support check`() {
        val mediaTest = mockk<MediaCodecCapabilitiesTest>(relaxed = true)
        every { mediaTest.supportsAV1DolbyVision() } returns true

        val profile =
            buildProfile(
                mediaTest,
                decodeAv1 = false,
                forceDisabledHdr = setOf(WholphinVideoRangeType.DOVI.serialName),
            )
        Assert.assertTrue(unsupportedRangeTypes(profile, Codec.Video.AV1).contains(WholphinVideoRangeType.DOVI.serialName))
    }
}
