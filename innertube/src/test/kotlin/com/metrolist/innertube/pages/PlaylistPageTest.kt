package com.metrolist.innertube.pages

import com.metrolist.innertube.models.Artist
import com.metrolist.innertube.models.Run
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaylistPageTest {
    @Test
    fun `song count is found in every language`() {
        fun count(vararg runs: String) = PlaylistPage.songCountFromSubtitle(runs.toList())
        assertEquals("8 şarkı", count("8 şarkı", " • ", "45 dakika"))
        assertEquals("1.234 şarkı", count("1.234 şarkı", " • ", "80+ saat"))
        assertEquals("30 şarkı", count("1,2 Mn görüntüleme", " • ", "30 şarkı", " • ", "2 saat, 5 dakika"))
        assertEquals("8 songs", count("8 songs", " • ", "45 minutes"))
        assertEquals("8 songs", count("1M views", " • ", "8 songs", " • ", "2 hours"))
        assertEquals("8 songs", count("1M views", " • ", "8 songs"))
        assertEquals("12 Titel", count("12 Titel"))
        assertNull(count("Playlist"))
    }

    @Test
    fun `legacy detail subtitle has an owner in its second section`() {
        assertEquals(
            Artist("Owner & Friends", null),
            PlaylistPage.ownerFromDetailSubtitle(
                listOf(
                    Run("Playlist", null),
                    Run(" • ", null),
                    Run("Owner & Friends", null),
                    Run(" • ", null),
                    Run("14 songs", null),
                ),
            ),
        )
        assertNull(PlaylistPage.ownerFromDetailSubtitle(listOf(Run("canción", null))))
        assertNull(PlaylistPage.ownerFromDetailSubtitle(listOf(Run("Playlist", null), Run(" • ", null), Run(" ", null))))
    }
}
