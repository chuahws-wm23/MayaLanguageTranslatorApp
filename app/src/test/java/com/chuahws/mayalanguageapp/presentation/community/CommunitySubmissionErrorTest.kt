package com.chuahws.mayalanguageapp.presentation.community

import org.junit.Assert.assertEquals
import org.junit.Test

class CommunitySubmissionErrorTest {
    @Test fun missingEndpointUsesPlainLanguage() {
        assertEquals("Forum posting is unavailable right now. Your draft is still here.",
            communityNotFoundMessage("NOT_FOUND"))
    }

    @Test fun unavailableThreadKeepsItsSpecificExplanation() {
        val reason = "This thread is no longer available."
        assertEquals(reason, communityNotFoundMessage(reason))
    }
}
