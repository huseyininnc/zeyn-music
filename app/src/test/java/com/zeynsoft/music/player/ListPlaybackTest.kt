package com.zeynsoft.music.player

import com.zeynsoft.music.player.ListPlayback.Action
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListPlaybackTest {
    private val list = (1..20).map { "s$it" }

    @Test fun sameOrder() = assertTrue(ListPlayback.isFromList(list, list))
    @Test fun shuffled() = assertTrue(ListPlayback.isFromList(list.shuffled(), list))
    @Test fun autoplayAppended() = assertTrue(ListPlayback.isFromList(list + listOf("r1", "r2", "r3"), list))
    @Test fun otherList() = assertFalse(ListPlayback.isFromList((1..20).map { "x$it" }, list))
    @Test fun noQueue() = assertFalse(ListPlayback.isFromList(emptyList(), list))
    @Test fun noList() = assertFalse(ListPlayback.isFromList(list, emptyList()))
    @Test fun singleSongFromThisList() = assertFalse(ListPlayback.isFromList(listOf("s3"), list))
    @Test fun smallOverlapIsNotSameList() = assertFalse(ListPlayback.isFromList(list.take(5) + (1..15).map { "x$it" }, list))
    @Test fun slightlyDifferentRemoteFilter() = assertTrue(ListPlayback.isFromList(list.drop(1), list))
    @Test fun oneSongList() {
        assertTrue(ListPlayback.isFromList(listOf("a"), listOf("a")))
        assertFalse(ListPlayback.isFromList(listOf("b"), listOf("a")))
    }

    @Test fun buttonStates() {
        assertTrue(ListPlayback.showPause(fromList = true, playWhenReady = true, ended = false))
        assertFalse(ListPlayback.showPause(fromList = true, playWhenReady = false, ended = false))
        assertFalse(ListPlayback.showPause(fromList = false, playWhenReady = true, ended = false))
        assertFalse(ListPlayback.showPause(fromList = true, playWhenReady = true, ended = true))
    }

    @Test fun buttonActions() {
        assertEquals(Action.PAUSE, ListPlayback.action(fromList = true, playWhenReady = true, ended = false))
        assertEquals(Action.RESUME, ListPlayback.action(fromList = true, playWhenReady = false, ended = false))
        assertEquals(Action.PLAY_LIST, ListPlayback.action(fromList = false, playWhenReady = true, ended = false))
        assertEquals(Action.PLAY_LIST, ListPlayback.action(fromList = false, playWhenReady = false, ended = false))
        assertEquals(Action.PLAY_LIST, ListPlayback.action(fromList = true, playWhenReady = true, ended = true))
    }
}
