package br.com.andwele.sous.feature.home

import br.com.andwele.sous.core.domain.FailureReason
import br.com.andwele.sous.core.domain.Outcome
import br.com.andwele.sous.core.domain.secret.SecretGateway
import br.com.andwele.sous.core.domain.secret.SecretName
import br.com.andwele.sous.core.domain.telemetry.LogLevel
import br.com.andwele.sous.core.domain.telemetry.Logger
import br.com.andwele.sous.core.domain.voice.LiveEvent
import br.com.andwele.sous.core.domain.voice.LiveGateway
import br.com.andwele.sous.core.domain.voice.LiveSession
import br.com.andwele.sous.core.domain.voice.LiveSetup
import br.com.andwele.sous.core.domain.voice.MicEvent
import br.com.andwele.sous.core.domain.voice.MicGateway
import br.com.andwele.sous.core.domain.voice.SpeakerGateway
import br.com.andwele.sous.core.domain.voice.ToolSpec
import br.com.andwele.sous.core.ui.VoiceState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

@OptIn(ExperimentalCoroutinesApi::class)
class VoiceControllerTest {
    private val lsSessions = mutableListOf<FakeSession>()
    private val lsSetups = mutableListOf<LiveSetup>()
    private val cSession: FakeSession get() = lsSessions.last()
    private val cSpeaker = FakeSpeaker()
    private var iOpened = 0

    private fun TestScope.controller(
        sKey: String? = "k",
        lReadMs: Long = 0,
        cTools: VoiceTools = NoVoiceTools,
        blWebSearch: Boolean = false,
        cSecrets: SecretGateway = FakeSecrets(sKey = sKey, lReadMs = lReadMs),
    ) = VoiceController(
        cScope = backgroundScope,
        cDispatcher = StandardTestDispatcher(testScheduler),
        cSecrets = cSecrets,
        cMic = FakeMic(),
        cLive = object : LiveGateway {
            override fun open(sApiKey: String, tSetup: LiveSetup): Outcome<LiveSession> {
                iOpened++
                lsSetups += tSetup
                return Outcome.Success(FakeSession().also { lsSessions += it })
            }
        },
        cSpeaker = cSpeaker,
        cLogger = SilentLogger,
        cTools = cTools,
        tSetup = LiveSetup(sSystemPrompt = "P", lsTools = cTools.lsSpecs, blWebSearch = blWebSearch),
        fnDeviceContext = { "CTX" },
        lListenTimeoutMs = 15_000,
        fnNowMs = { testScheduler.currentTime },
    )

    @Test
    fun withoutAKeyItStaysIdleAndSaysSo() = runTest {
        val cVoice = controller(sKey = null)

        cVoice.onTalk()
        runCurrent()

        assertEquals(VoiceUiState(VoiceState.IDLE, VoiceNotice.NO_KEY), cVoice.flUiState.value)
    }

    @Test
    fun aKeystoreFailureShowsUnavailableNotNoKey() = runTest {
        val cVoice = controller(cSecrets = BrokenSecrets)

        cVoice.onTalk()
        runCurrent()

        assertEquals(VoiceUiState(VoiceState.IDLE, VoiceNotice.UNAVAILABLE), cVoice.flUiState.value)
    }

    @Test
    fun aDoubleTapWhileTheKeyIsReadLeavesTheOrbUsable() = runTest {
        val cVoice = controller(lReadMs = 50)

        cVoice.onTalk()
        cVoice.onTalk()
        advanceTimeBy(100)

        assertEquals(VoiceUiState(VoiceState.IDLE, null), cVoice.flUiState.value)
        assertTrue(iOpened <= 1)
        cVoice.onTalk()
        advanceTimeBy(100)
        assertEquals(VoiceState.THINKING, cVoice.flUiState.value.enVoice)
    }

    @Test
    fun listensThenSpeaksThenListensAgainWithoutHearingItself() = runTest {
        val cVoice = controller()
        cVoice.onTalk()
        runCurrent()
        assertEquals(VoiceState.THINKING, cVoice.flUiState.value.enVoice)

        cSession.emit(LiveEvent.Ready)
        advanceTimeBy(350)
        assertEquals(VoiceState.LISTENING, cVoice.flUiState.value.enVoice)
        val iSentWhileListening = cSession.iAudioSent
        assertTrue(iSentWhileListening >= 3)

        cSession.emit(LiveEvent.Audio(ByteArray(4)))
        cSession.emit(LiveEvent.Audio(ByteArray(4)))
        runCurrent()
        assertEquals(VoiceState.SPEAKING, cVoice.flUiState.value.enVoice)
        cSession.emit(LiveEvent.TurnComplete)
        advanceTimeBy(150)
        assertEquals(VoiceState.SPEAKING, cVoice.flUiState.value.enVoice)
        assertEquals(iSentWhileListening, cSession.iAudioSent)

        advanceTimeBy(100)
        assertEquals(VoiceState.LISTENING, cVoice.flUiState.value.enVoice)
        assertEquals(2, cSpeaker.iWritten)

        // The last 300 ms of the reply are still in the speaker and the room: the mic waits for them.
        advanceTimeBy(250)
        assertEquals(iSentWhileListening, cSession.iAudioSent)
        advanceTimeBy(100)
        assertEquals(iSentWhileListening + 1, cSession.iAudioSent)
    }

    @Test
    fun aTapWhileSpeakingCutsOffTheRestOfThatReply() = runTest {
        val cVoice = controller()
        cVoice.onTalk()
        runCurrent()
        cSession.emit(LiveEvent.Ready)
        cSession.emit(LiveEvent.Audio(ByteArray(4)))
        runCurrent()

        cVoice.onTalk()
        runCurrent()
        cSession.emit(LiveEvent.Audio(ByteArray(4)))
        advanceTimeBy(500)

        assertEquals(VoiceState.LISTENING, cVoice.flUiState.value.enVoice)
        assertEquals(1, cSpeaker.iFlushed)
        assertEquals(1, cSpeaker.iWritten)
    }

    @Test
    fun interruptingThenClosingDoesNotDropAudioOfTheNextSession() = runTest {
        val cVoice = controller()
        cVoice.onTalk()
        runCurrent()
        cSession.emit(LiveEvent.Ready)
        cSession.emit(LiveEvent.Audio(ByteArray(4)))
        runCurrent()
        // Cuts Sous off, then ends the conversation before the service says that reply is over.
        cVoice.onTalk()
        runCurrent()
        cVoice.onTalk()
        runCurrent()
        val iWrittenBefore = cSpeaker.iWritten

        cVoice.onTalk()
        runCurrent()
        cSession.emit(LiveEvent.Ready)
        cSession.emit(LiveEvent.Audio(ByteArray(4)))
        advanceTimeBy(150)

        assertEquals(VoiceState.SPEAKING, cVoice.flUiState.value.enVoice)
        assertEquals(iWrittenBefore + 1, cSpeaker.iWritten)
    }

    @Test
    fun aSessionThatEndsMidReplyDoesNotLeaveTheNextOneStuckInSpeaking() = runTest {
        val cVoice = controller()
        cVoice.onTalk()
        runCurrent()
        cSession.emit(LiveEvent.Ready)
        repeat(3) { cSession.emit(LiveEvent.Audio(ByteArray(4))) }
        cSession.emit(LiveEvent.Ended(enReason = FailureReason.UNAVAILABLE, iCode = 1011))
        runCurrent()
        assertEquals(VoiceState.IDLE, cVoice.flUiState.value.enVoice)

        cVoice.onTalk()
        runCurrent()
        cSession.emit(LiveEvent.Ready)
        cSession.emit(LiveEvent.Audio(ByteArray(4)))
        cSession.emit(LiveEvent.TurnComplete)
        advanceTimeBy(150)

        assertEquals(VoiceState.LISTENING, cVoice.flUiState.value.enVoice)
    }

    @Test
    fun aRefusedKeyEndsWithThatNotice() = runTest {
        val cVoice = controller()
        cVoice.onTalk()
        runCurrent()

        cSession.emit(LiveEvent.Ended(enReason = FailureReason.UNAUTHORIZED, iCode = 401))
        runCurrent()

        assertEquals(VoiceUiState(VoiceState.IDLE, VoiceNotice.KEY_REFUSED), cVoice.flUiState.value)
        assertEquals(0, cSpeaker.iOpen)
    }

    @Test
    fun aQuietSessionClosesItself() = runTest {
        val cVoice = controller()
        cVoice.onTalk()
        runCurrent()
        cSession.emit(LiveEvent.Ready)
        runCurrent()

        advanceTimeBy(15_001)

        assertEquals(VoiceUiState(VoiceState.IDLE, null), cVoice.flUiState.value)
        assertTrue(cSession.blClosed)
    }

    @Test
    fun aToolCallRunsTheToolAndAnswersWithTheSameId() = runTest {
        val cTools = object : VoiceTools {
            val lsCalls = mutableListOf<Pair<String, Map<String, Any?>>>()
            override val lsSpecs = emptyList<ToolSpec>()
            override suspend fun call(sName: String, mpArgs: Map<String, Any?>): Map<String, Any?> {
                lsCalls += sName to mpArgs
                return mapOf("status" to "started")
            }
        }
        val cVoice = controller(cTools = cTools)
        cVoice.onTalk()
        runCurrent()
        cSession.emit(LiveEvent.Ready)
        runCurrent()

        cSession.emit(LiveEvent.ToolCall(sId = "call-7", sName = "start_timer", mpArgs = mapOf("minutes" to 5)))
        runCurrent()

        assertEquals(listOf("start_timer" to mapOf<String, Any?>("minutes" to 5)), cTools.lsCalls)
        assertEquals(listOf(Triple("call-7", "start_timer", mapOf<String, Any?>("status" to "started"))), cSession.lsToolResults)
        assertEquals(VoiceState.LISTENING, cVoice.flUiState.value.enVoice)
    }

    @Test
    fun aSlowToolDoesNotLetTheQuietTimeoutEndTheSession() = runTest {
        val cTools = object : VoiceTools {
            override val lsSpecs = emptyList<ToolSpec>()
            override suspend fun call(sName: String, mpArgs: Map<String, Any?>): Map<String, Any?> {
                delay(10_000)
                return mapOf("status" to "ok")
            }
        }
        val cVoice = controller(cTools = cTools)
        cVoice.onTalk()
        runCurrent()
        cSession.emit(LiveEvent.Ready)
        runCurrent()
        advanceTimeBy(10_000)

        cSession.emit(LiveEvent.ToolCall(sId = "call-1", sName = "web_search", mpArgs = mapOf("question" to "q")))
        runCurrent()
        advanceTimeBy(9_000)
        assertEquals(VoiceState.LISTENING, cVoice.flUiState.value.enVoice)
        assertFalse(cSession.blClosed)

        advanceTimeBy(1_001)
        assertEquals("call-1", cSession.lsToolResults.single().first)
        assertFalse(cSession.blClosed)

        // After the result, the cook gets the full quiet time again.
        advanceTimeBy(15_001)
        assertTrue(cSession.blClosed)
    }

    @Test
    fun aToolThatSearchesTheWebTurnsOffTheBuiltInSearch() = runTest {
        val cTools = object : VoiceTools {
            override val lsSpecs = emptyList<ToolSpec>()
            override val blSearchesTheWeb = true
            override suspend fun call(sName: String, mpArgs: Map<String, Any?>): Map<String, Any?> = emptyMap()
        }
        val cVoice = VoiceController(
            cScope = backgroundScope,
            cDispatcher = StandardTestDispatcher(testScheduler),
            cSecrets = FakeSecrets(sKey = "k", lReadMs = 0),
            cMic = FakeMic(),
            cLive = object : LiveGateway {
                override fun open(sApiKey: String, tSetup: LiveSetup): Outcome<LiveSession> {
                    lsSetups += tSetup
                    return Outcome.Success(FakeSession().also { lsSessions += it })
                }
            },
            cSpeaker = cSpeaker,
            cLogger = SilentLogger,
            cTools = cTools,
            fnDeviceContext = { "CTX" },
        )
        cVoice.onTalk()
        runCurrent()

        assertFalse(lsSetups.single().blWebSearch)
        assertFalse(lsSetups.single().sSystemPrompt.contains("not available"))
    }

    /** One full exchange that leaves [sHandle] with the controller, then a tap that ends the session. */
    private fun TestScope.talkAndStop(cVoice: VoiceController, sHandle: String?) {
        cVoice.onTalk()
        runCurrent()
        cSession.emit(LiveEvent.Ready)
        sHandle?.let { cSession.emit(LiveEvent.Resumable(sHandle = it)) }
        runCurrent()
        cVoice.onTalk()
        runCurrent()
    }

    @Test
    fun theDeviceContextTellsTheModelTheLocalDateAndZone() {
        val sContext = deviceContext(lNowMs = 0, cZone = TimeZone.getTimeZone("UTC"))

        assertEquals("Local date and time on the tablet: quinta-feira, 1 de janeiro de 1970, 00:00, time zone UTC.", sContext)
    }

    @Test
    fun theNextTapResumesTheSameConversation() = runTest {
        val cVoice = controller()

        talkAndStop(cVoice, sHandle = "h-1")
        advanceTimeBy(60_000)
        cVoice.onTalk()
        runCurrent()

        assertEquals(listOf(null, "h-1"), lsSetups.map { it.sResumeHandle })
        assertEquals("P\nCTX", lsSetups.last().sSystemPrompt)
    }

    @Test
    fun aConversationIdleForTooLongStartsOver() = runTest {
        val cVoice = controller()

        talkAndStop(cVoice, sHandle = "h-1")
        advanceTimeBy(111L * 60 * 1_000)
        cVoice.onTalk()
        runCurrent()

        assertEquals(null, lsSetups.last().sResumeHandle)
    }

    @Test
    fun aFailedReconnectDoesNotExtendTheResumeWindow() = runTest {
        val cVoice = controller()
        talkAndStop(cVoice, sHandle = "h-1")
        advanceTimeBy(100L * 60 * 1_000)
        cVoice.onTalk()
        runCurrent()
        cVoice.onTalk()
        runCurrent()

        advanceTimeBy(20L * 60 * 1_000)
        cVoice.onTalk()
        runCurrent()

        // 120 minutes after the conversation, the session that never got ready in between must not count as use.
        assertEquals(listOf(null, "h-1", null), lsSetups.map { it.sResumeHandle })
    }

    @Test
    fun aRetryClosesTheSessionItReplaces() = runTest {
        val cVoice = controller()
        talkAndStop(cVoice, sHandle = "h-1")
        cVoice.onTalk()
        runCurrent()

        cSession.emit(LiveEvent.Ended(enReason = FailureReason.UNAVAILABLE, iCode = 1008))
        runCurrent()

        assertEquals(listOf(true, true, false), lsSessions.map { it.blClosed })
    }

    @Test
    fun aRefusedHandleRetriesOnceAsANewConversation() = runTest {
        val cVoice = controller()
        talkAndStop(cVoice, sHandle = "h-1")
        cVoice.onTalk()
        runCurrent()

        cSession.emit(LiveEvent.Ended(enReason = FailureReason.UNAVAILABLE, iCode = 1008))
        runCurrent()

        assertEquals(listOf(null, "h-1", null), lsSetups.map { it.sResumeHandle })
        assertEquals(VoiceUiState(VoiceState.THINKING, null), cVoice.flUiState.value)
        cSession.emit(LiveEvent.Ended(enReason = FailureReason.UNAVAILABLE, iCode = 1011))
        runCurrent()
        assertEquals(3, iOpened)
        assertEquals(VoiceUiState(VoiceState.IDLE, VoiceNotice.UNAVAILABLE), cVoice.flUiState.value)
    }

    @Test
    fun aRefusedSearchFallsBackToTalkingAndTriesSearchAgainLater() = runTest {
        // A free tier key has no quota for search in Live sessions: the service closes with 1011 before setup.
        val cVoice = controller(blWebSearch = true)
        talkAndStop(cVoice, sHandle = "h-1")
        cVoice.onTalk()
        runCurrent()

        cSession.emit(LiveEvent.Ended(enReason = FailureReason.UNAVAILABLE, iCode = 1011))
        runCurrent()

        // Search goes first and the conversation is kept.
        assertEquals(listOf(true, true, false), lsSetups.map { it.blWebSearch })
        assertEquals("h-1", lsSetups.last().sResumeHandle)
        assertTrue(lsSetups.last().sSystemPrompt.contains("Web search is not available"))
        cSession.emit(LiveEvent.Ready)
        runCurrent()
        assertEquals(VoiceState.LISTENING, cVoice.flUiState.value.enVoice)

        cVoice.onTalk()
        runCurrent()
        cVoice.onTalk()
        runCurrent()
        assertEquals(false, lsSetups.last().blWebSearch)

        cVoice.onTalk()
        runCurrent()
        advanceTimeBy(61L * 60 * 1_000)
        cVoice.onTalk()
        runCurrent()
        assertEquals(true, lsSetups.last().blWebSearch)
    }

    @Test
    fun aTapWhileListeningEndsTheConversation() = runTest {
        val cVoice = controller()
        cVoice.onTalk()
        runCurrent()
        cSession.emit(LiveEvent.Ready)
        runCurrent()

        cVoice.onTalk()
        runCurrent()

        assertEquals(VoiceUiState(VoiceState.IDLE, null), cVoice.flUiState.value)
        assertTrue(cSession.blClosed)
        assertEquals(0, cSpeaker.iOpen)
    }
}

private class FakeSession : LiveSession {
    private val cEvents = Channel<LiveEvent>(Channel.UNLIMITED)
    var iAudioSent = 0
    var blClosed = false
    val lsToolResults = mutableListOf<Triple<String, String, Map<String, Any?>>>()

    override val flEvents: Flow<LiveEvent> = cEvents.receiveAsFlow()

    fun emit(cEvent: LiveEvent) {
        cEvents.trySend(cEvent)
    }

    override fun sendAudio(baPcm: ByteArray): Outcome<Unit> {
        iAudioSent++
        return Outcome.Success(Unit)
    }

    override fun sendToolResult(sId: String, sName: String, mpResult: Map<String, Any?>): Outcome<Unit> {
        lsToolResults += Triple(sId, sName, mpResult)
        return Outcome.Success(Unit)
    }

    override fun close(): Outcome<Unit> {
        blClosed = true
        cEvents.trySend(LiveEvent.Ended(enReason = null))
        return Outcome.Success(Unit)
    }
}

/** Each write takes 100 ms, as a real buffer would. */
private class FakeSpeaker : SpeakerGateway {
    var iOpen = 0
    var iWritten = 0
    var iFlushed = 0

    override fun open(): Outcome<Unit> {
        iOpen++
        return Outcome.Success(Unit)
    }

    override suspend fun write(baPcm: ByteArray): Outcome<Unit> {
        delay(100)
        iWritten++
        return Outcome.Success(Unit)
    }

    override fun flush(): Outcome<Unit> {
        iFlushed++
        return Outcome.Success(Unit)
    }

    override fun close(): Outcome<Unit> {
        iOpen--
        return Outcome.Success(Unit)
    }
}

private class FakeMic : MicGateway {
    override fun capture(): Flow<MicEvent> = flow {
        while (true) {
            emit(MicEvent.Frame(ByteArray(2)))
            delay(100)
        }
    }
}

/** [lReadMs] stands in for the keystore, which takes hundreds of milliseconds on the tablet. */
private class FakeSecrets(private val sKey: String?, private val lReadMs: Long) : SecretGateway {
    override suspend fun read(enName: SecretName): Outcome<String?> {
        delay(lReadMs)
        return Outcome.Success(sKey)
    }

    override suspend fun write(enName: SecretName, sValue: String): Outcome<Unit> = Outcome.Success(Unit)
    override suspend fun clear(enName: SecretName): Outcome<Unit> = Outcome.Success(Unit)
}

/** The keystore of the MT6580 can be unavailable right after a boot. */
private object BrokenSecrets : SecretGateway {
    override suspend fun read(enName: SecretName): Outcome<String?> = Outcome.Failure(FailureReason.UNAVAILABLE)
    override suspend fun write(enName: SecretName, sValue: String): Outcome<Unit> = Outcome.Success(Unit)
    override suspend fun clear(enName: SecretName): Outcome<Unit> = Outcome.Success(Unit)
}

private object SilentLogger : Logger {
    override fun isLoggable(enLevel: LogLevel): Boolean = false
    override fun write(enLevel: LogLevel, sModule: String, sMessage: String, eCause: Throwable?) = Unit
}
