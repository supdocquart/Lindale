package com.metrolist.paxsenix

import com.metrolist.paxsenix.models.SearchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaxsenixScoreTest {
    @Test
    fun theVersionWithTheRightLengthWins() {
        fun result(id: String, seconds: Int) =
            SearchResult(id = id, trackName = "That Guy", artistName = "Tyler, The Creator", duration = seconds)
        val scored = Paxsenix.scoreAndFilterResults(
            listOf(result("live", 265), result("album", 167)), "THAT GUY", "Tyler, The Creator", 168,
        )
        assertEquals("album", scored.first().first.id)
        assertTrue("a matching length must raise the score", scored.first().second > 130)
    }
}
