package com.zeynsoft.music.player

/**
 * Pure logic for the big play button on list/album pages: does the current queue come from this list,
 * and what should the button show/do? Kept free of Android types so it can be unit-tested.
 */
object ListPlayback {
    enum class Action { PAUSE, RESUME, PLAY_LIST }

    /**
     * True when the player's queue was started from [listIds]. The queue's first `listIds.size` items must be
     * (almost) the same set as the list: covers normal play, shuffle-play (shuffled order) and autoplay tracks
     * appended at the end. A small tolerance (90%) absorbs remote playlists that re-filter slightly differently.
     */
    fun isFromList(queueIds: List<String>, listIds: List<String>): Boolean {
        if (listIds.isEmpty() || queueIds.isEmpty()) return false
        val list = listIds.toSet()
        val head = queueIds.take(listIds.size).toSet()
        val common = head.count { it in list }
        val need = { n: Int -> (n * 9 + 9) / 10 } // ceil(0.9 * n)
        return common >= need(list.size) && common >= need(head.size)
    }

    /** Whether the big button should show the pause icon. */
    fun showPause(fromList: Boolean, playWhenReady: Boolean, ended: Boolean) = fromList && playWhenReady && !ended

    /** What tapping the big button should do. */
    fun action(fromList: Boolean, playWhenReady: Boolean, ended: Boolean): Action = when {
        !fromList || ended -> Action.PLAY_LIST
        playWhenReady -> Action.PAUSE
        else -> Action.RESUME
    }
}
