package com.akashsirra.damn

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class MessagingSmokeTest {
    @get:Rule val device = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String) {
        device.waitUntil(20_000) { device.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun syntheticPeerCanExchangeTextWithTheNativeApp() {
        // CI reverses emulator loopback to a disposable, runner-local backend.
        // These synthetic users cannot reach a cloud or production database.
        val peerApi = Api("http://127.0.0.1:4000")
        val suffix = UUID.randomUUID().toString().take(8)
        val password = "CI-fixture-only-587!"
        val (alice, bob) = runBlocking {
            peerApi.signIn("alice_$suffix", password, register = true) to
                peerApi.signIn("bob_$suffix", password, register = true)
        }

        device.onNodeWithTag("auth-field-Username").performScrollTo().performTextInput(alice.user.username)
        device.onNodeWithTag("auth-field-Password").performScrollTo().performTextInput(password)
        device.onNodeWithText("Sign in").performScrollTo().performClick()
        waitFor("Chats")
        device.onNodeWithTag("contact-username").performTextInput(bob.user.username)
        device.onNodeWithText("Add").performClick()
        waitFor(bob.user.username)

        val outgoing = "Native hello $suffix"
        device.onNodeWithTag("message-draft").performTextInput(outgoing)
        device.onNodeWithText("Send").performClick()
        waitFor(outgoing)
        device.onNodeWithText(outgoing).assertIsDisplayed()

        val reply = "Peer reply $suffix"
        runBlocking {
            assertTrue(peerApi.history(bob, alice.user).any { it.content == outgoing })
            peerApi.send(bob, alice.user, reply)
        }
        waitFor(reply)
        device.onNodeWithText(reply).assertIsDisplayed()
    }
}
