package nz.mega.android.bindingsample.features

import org.junit.Assert.*
import org.junit.Test

class MediaLauncherTest {
    @Test fun detectsImageAndVideoMimeTypesIncludingFallbacks() {
        assertEquals("image/jpeg", MediaLauncher.mime("photo.JPG"))
        assertEquals("image/heic", MediaLauncher.mime("live.heic"))
        assertEquals("image/avif", MediaLauncher.mime("modern.avif"))
        assertEquals("video/mp4", MediaLauncher.mime("clip.mp4"))
        assertEquals("video/x-matroska", MediaLauncher.mime("movie.mkv"))
        assertEquals("application/octet-stream", MediaLauncher.mime("README"))
    }
}
