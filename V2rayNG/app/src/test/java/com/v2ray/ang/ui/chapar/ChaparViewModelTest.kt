package com.v2ray.ang.ui.chapar

import com.v2ray.ang.R
import com.v2ray.ang.dto.ConnectionTestResult
import com.v2ray.ang.dto.ExitCountry
import com.v2ray.ang.dto.TrafficTotals
import com.v2ray.ang.ui.main.MainServiceEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Instant

/** The screen's state machine against a fake daemon and a fake backend (audit findings 5, 6, 11, 17, 20, B4, B5, B8, B9, B12). */
@OptIn(ExperimentalCoroutinesApi::class)
class ChaparViewModelTest {

    private class FakePlatform : ChaparPlatform {
        val events = Channel<MainServiceEvent>(Channel.UNLIMITED)
        override val serviceEvents: Flow<MainServiceEvent> = events.receiveAsFlow()
        var stops = 0
        var reloads = 0
        var queries = 0
        var restarts = mutableListOf<() -> Unit>()
        val errors = mutableListOf<Int>()
        val successes = mutableListOf<Int>()
        override fun initAssets() = Unit
        override fun queryServiceState() { queries++ }
        val checks = mutableListOf<String>()
        var trafficQueries = 0
        override fun queryTraffic() { trafficQueries++ }
        override fun checkTunnel(requestId: String) { checks += requestId }
        var internet = true
        override fun phoneHasInternet() = internet
        override fun stopVpn() { stops++ }
        override fun reloadVpn() { reloads++ }
        override fun rebuildVpn(onNotRunning: () -> Unit) { restarts += onNotRunning }
        override fun showError(resId: Int) { errors += resId }
        override fun showSuccess(resId: Int) { successes += resId }
        override fun close() = Unit
    }

    private class MemorySession : SessionStore {
        var token: String? = "sess"
        override fun token() = token
        override fun nickname() = "sunrise_42"
        override fun save(token: String, nickname: String) { this.token = token }
        override fun clear() { token = null }
    }

    private class MemoryDiagnostics : DiagnosticsStore {
        var lines = listOf<String>()
        override fun read() = lines
        override fun write(lines: List<String>) { this.lines = lines }
    }

    private class MemoryBypass : BypassStore {
        var chosen = setOf<String>()
        override fun selected() = chosen
        override fun save(packages: Set<String>) { chosen = packages }
    }

    private val query = "encryption=none&flow=xtls-rprx-vision&security=reality&sni=www.example.org&fp=chrome&pbk=PUB&sid=ab12&type=tcp"
    private val bothModes = "vless://k@api.example.com:8443?$query#Chapar-Iran\nvless://k@api.example.com:8444?$query#Chapar-Tor"
    private val me = """{"nickname":"sunrise_42","status":"active","used_bytes":0,"quota_bytes":10737418240,"resets_at":"2026-11-01T00:00:00+00:00"}"""

    /** (method, path) -> (HTTP status, body). */
    private val routes = mutableMapOf(
        ("GET" to "/api/v1/me") to (200 to me),
        ("POST" to "/api/v1/connect") to (200 to bothModes),
        ("POST" to "/api/v1/feedback") to (204 to ""),
    )

    /** Bodies of the messages the fake backend received. */
    private val sentFeedback = mutableListOf<String>()
    private var serverDown = false
    private var statusQuestions = 0
    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        if (request.url.encodedPath == "/api/v1/status") statusQuestions++
        if (serverDown) throw java.net.ConnectException("refused")
        if (request.url.encodedPath == "/api/v1/feedback") {
            sentFeedback += okio.Buffer().also { request.body!!.writeTo(it) }.readUtf8()
        }
        val (code, text) = routes[request.method to request.url.encodedPath] ?: (404 to """{"error":"not_found"}""")
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("x")
            .body(text.toResponseBody("application/json".toMediaType())).build()
    }.build()

    private val dispatcher = StandardTestDispatcher()
    private val platform = FakePlatform()
    private val store = FakeLinkStore().apply {
        shareLinkRemarks = { text -> text.lines().filter { it.startsWith("vless://") }.map { it.substringAfter('#') } }
    }
    private val repository = ChaparRepository(store) { false }
    private val diagnosticsStore = MemoryDiagnostics()
    private val bypass = MemoryBypass()
    private lateinit var vm: ChaparViewModel
    private var clock = 0L

    private val rules = FakeRulesStore()
    private var updateChecks = 0
    private var updateAnswer: () -> AppUpdate? = { null }

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        vm = ChaparViewModel(
            platform,
            repository,
            ChaparAccountService(ChaparApi("https://api.example.com", client), MemorySession(), repository, "api.example.com"),
            ChaparDiagnostics(diagnosticsStore) { Instant.EPOCH },
            bypass,
            rules,
            { listOf(InstalledApp("com.bank", "Bank")) },
            { updateChecks++; updateAnswer() },
            dispatcher,
            now = { clock },
        )
    }

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private val state get() = vm.uiState.value
    private fun TestScope.emit(event: MainServiceEvent) {
        platform.events.trySend(event)
        runCurrent()
    }

    private fun TestScope.connected() {
        vm.refresh()
        advanceUntilIdle()
        vm.toggleConnection()
        advanceUntilIdle()
        vm.onStartRequested()
        emit(MainServiceEvent.StateStartSuccess)
        assertEquals(ConnectionState.Connected, state.connection)
    }

    @Test
    fun aNewerVersionIsShownAndAskedForAtMostOnceAnHour() = runTest(dispatcher) {
        val update = AppUpdate("0.2.0", "https://api.example.com/files/Chapar_0.2.0_arm64-v8a.apk")
        updateAnswer = { update }
        vm.refresh()
        advanceUntilIdle()
        assertEquals(update, state.update)
        clock += ChaparViewModel.UPDATE_EVERY_MS - 1
        vm.refresh()
        advanceUntilIdle()
        assertEquals(1, updateChecks)
        clock += 1
        updateAnswer = { null } // installed in the meantime
        vm.refresh()
        advanceUntilIdle()
        assertEquals(2, updateChecks)
        assertEquals(null, state.update)
    }

    @Test
    fun aFailedUpdateCheckIsSilentAndTriedAgainAtTheNextOpening() = runTest(dispatcher) {
        updateAnswer = { throw ChaparApiException(ChaparApiException.NETWORK) }
        vm.refresh()
        advanceUntilIdle()
        assertEquals(null, state.update)
        assertEquals(emptyList<Int>(), platform.errors)
        vm.refresh()
        advanceUntilIdle()
        assertEquals(2, updateChecks)
    }

    @Test
    fun aStoredTorProfileOfAnOlderVersionIsLeftForIran() = runTest(dispatcher) {
        val iran = store.addServer(FakeLinkStore.DEFAULT, "Chapar-Iran")
        val tor = store.addServer(FakeLinkStore.DEFAULT, "Chapar-Tor")
        store.selectServer(tor)
        vm.refresh()
        advanceUntilIdle()
        assertEquals(iran, store.selectedServer())
        assertEquals(iran, state.selectedGuid)
        assertEquals(listOf("Chapar-Iran"), state.profiles.map { it.remarks })
        assertEquals(1, platform.reloads) // a VPN that already runs with Tor switches in place
        vm.refresh()
        advanceUntilIdle()
        assertEquals(1, platform.reloads)
    }

    @Test
    fun onlyAStoredTorProfileAndNoServerIsNotStarted() = runTest(dispatcher) {
        store.selectServer(store.addServer(FakeLinkStore.DEFAULT, "Chapar-Tor"))
        routes["POST" to "/api/v1/connect"] = 503 to """{"error":"node_unavailable"}"""
        vm.refresh()
        advanceUntilIdle()
        vm.toggleConnection()
        advanceUntilIdle()
        assertEquals(ConnectionState.Disconnected, state.connection)
        assertEquals(1, platform.errors.size)
        assertEquals(null, state.selectedGuid)
    }

    @Test
    fun theCardShowsAddressAndSpeedAndIsEmptyAfterADisconnect() = runTest(dispatcher) {
        backgroundScope.launch { vm.watchTraffic() }
        runCurrent()
        assertEquals(0, platform.trafficQueries) // nothing is asked while not connected
        connected()
        val asked = platform.trafficQueries
        advanceTimeBy(2 * ChaparViewModel.TRAFFIC_EVERY_MS + 1)
        assertEquals(asked + 2, platform.trafficQueries)

        emit(MainServiceEvent.ExitCountryResult(ExitCountry("IR")))
        emit(MainServiceEvent.Traffic(TrafficTotals(up = 1_000, down = 10_000)))
        clock += 1_000
        emit(MainServiceEvent.Traffic(TrafficTotals(up = 1_500, down = 30_000)))
        assertEquals("IR", state.exit?.code)
        assertEquals(TrafficView(downPerSecond = 20_000, upPerSecond = 500, downTotal = 30_000, upTotal = 1_500), state.traffic)

        emit(MainServiceEvent.StateStopSuccess)
        assertNull(state.exit)
        assertEquals(TrafficView(), state.traffic)
        emit(MainServiceEvent.ExitCountryResult(ExitCountry("IR"))) // a late answer
        assertNull(state.exit)
        val stopped = platform.trafficQueries
        advanceTimeBy(5_000)
        assertEquals(stopped, platform.trafficQueries)
    }

    // ---- What the screen says about our server (D-089)

    private fun serverSays(word: String) { routes["GET" to "/api/v1/status"] = 200 to """{"state":"$word"}""" }

    private fun TestScope.screenVisible() {
        backgroundScope.launch { vm.watchServer() }
        runCurrent()
    }

    @Test
    fun theServersOwnWordIsShownAndAskedAgainSoonerWhileSomethingIsWrong() = runTest(dispatcher) {
        serverSays("ok")
        screenVisible()
        assertEquals(ServerStatus.ONLINE, state.server)
        assertNull(state.serverProblem)
        serverSays("maintenance")
        advanceTimeBy(ChaparViewModel.SERVER_EVERY_MS + 1)
        assertEquals(ServerStatus.MAINTENANCE, state.serverProblem)
        serverSays("trouble")
        advanceTimeBy(ChaparViewModel.SERVER_RETRY_MS + 1)
        assertEquals(ServerStatus.TROUBLE, state.serverProblem)
        serverSays("ok")
        advanceTimeBy(ChaparViewModel.SERVER_RETRY_MS + 1)
        assertNull(state.serverProblem)
    }

    @Test
    fun anUnknownWordOrAnOlderServerSaysNothing() = runTest(dispatcher) {
        screenVisible() // no such answer: 404
        assertEquals(ServerStatus.UNKNOWN, state.server)
        serverSays("something new")
        advanceTimeBy(ChaparViewModel.SERVER_EVERY_MS + 1)
        assertEquals(ServerStatus.UNKNOWN, state.server)
        assertNull(state.serverProblem)
    }

    @Test
    fun aSilentServerIsToldApartFromAPhoneWithoutInternet() = runTest(dispatcher) {
        serverDown = true
        screenVisible()
        assertEquals(ServerStatus.UNKNOWN, state.server) // one lost request proves nothing
        advanceTimeBy(ChaparViewModel.SERVER_SECOND_TRY_MS + 1)
        assertEquals(ServerStatus.UNREACHABLE, state.server)
        platform.internet = false
        advanceTimeBy(ChaparViewModel.SERVER_RETRY_MS + ChaparViewModel.SERVER_SECOND_TRY_MS + 1)
        assertEquals(ServerStatus.PHONE_OFFLINE, state.server)
    }

    @Test
    fun aGatewayErrorMeansTheServiceIsDown() = runTest(dispatcher) {
        routes["GET" to "/api/v1/status"] = 502 to ""
        screenVisible()
        advanceTimeBy(ChaparViewModel.SERVER_SECOND_TRY_MS + 1)
        assertEquals(ServerStatus.UNREACHABLE, state.server)
    }

    @Test
    fun aFailedConnectNamesTheServerInsteadOfAnErrorMessage() = runTest(dispatcher) {
        vm.refresh()
        advanceUntilIdle()
        serverDown = true
        vm.toggleConnection()
        advanceUntilIdle()
        assertEquals(ConnectionState.Disconnected, state.connection)
        assertEquals(ServerStatus.UNREACHABLE, state.serverProblem)
        assertEquals(emptyList<Int>(), platform.errors)
    }

    @Test
    fun aFailedConnectWithAHealthyServerStillShowsItsOwnError() = runTest(dispatcher) {
        serverSays("ok")
        routes["POST" to "/api/v1/connect"] = 503 to """{"error":"node_unavailable"}"""
        vm.refresh()
        advanceUntilIdle()
        vm.toggleConnection()
        advanceUntilIdle()
        assertNull(state.serverProblem)
        assertEquals(1, platform.errors.size)
    }

    @Test
    fun connectAsksTheServerAtOnceAndNamesTheProblemWhileConnecting() = runTest(dispatcher) {
        serverSays("ok")
        vm.refresh()
        advanceUntilIdle()
        screenVisible()
        val asked = statusQuestions
        serverSays("maintenance")
        vm.toggleConnection()
        runCurrent()
        assertEquals(asked + 1, statusQuestions)
        assertEquals(ConnectionState.Connecting, state.connection)
        assertEquals(ServerStatus.MAINTENANCE, state.serverProblem)
    }

    @Test
    fun aVpnThatWorksIsNeverCalledBroken() {
        val trouble = ChaparUiState(server = ServerStatus.TROUBLE, connection = ConnectionState.Connected)
        assertNull(trouble.copy(tunnel = TunnelHealth.OK).serverProblem)
        assertNull(trouble.copy(tunnel = TunnelHealth.UNKNOWN).serverProblem)
        assertEquals(ServerStatus.TROUBLE, trouble.copy(tunnel = TunnelHealth.DEAD).serverProblem)
        assertEquals(ServerStatus.TROUBLE, trouble.copy(connection = ConnectionState.Failed(null)).serverProblem)
        assertNull(trouble.copy(connection = ConnectionState.Disconnecting).serverProblem)
    }

    private fun lastReportLine() = diagnosticsStore.lines.last().substringAfter("  ")

    @Test
    fun refreshAlsoAsksTheDaemonWhetherTheVpnStillRuns() = runTest(dispatcher) {
        vm.refresh()
        advanceUntilIdle()
        assertEquals(1, platform.queries)
        emit(MainServiceEvent.StateNotRunning)
        assertEquals(ConnectionState.Disconnected, state.connection)
    }

    @Test
    fun theWatchdogStartsOnlyWhenTheActivityReallyStarts() = runTest(dispatcher) {
        vm.refresh()
        advanceUntilIdle()
        vm.toggleConnection()
        advanceUntilIdle()
        assertEquals(ConnectionState.Connecting, state.connection)
        assertTrue(vm.startStillWanted())

        // The screen is in the background: the start request waits, and no false "start failed" appears.
        advanceTimeBy(ChaparViewModel.WATCHDOG_MS * 2)
        assertEquals(ConnectionState.Connecting, state.connection)

        vm.onStartRequested()
        advanceTimeBy(ChaparViewModel.WATCHDOG_MS + 1)
        assertEquals(ConnectionState.Failed(null), state.connection)
        assertEquals(1, platform.stops)
    }

    @Test
    fun connectAfterAFailureSurvivesTheQuickStopAnswer() = runTest(dispatcher) {
        vm.refresh()
        advanceUntilIdle()
        emit(MainServiceEvent.StateStartFailure("boom"))
        assertEquals(ConnectionState.Failed("boom"), state.connection)

        vm.toggleConnection()
        runCurrent()
        assertEquals(1, platform.stops) // the old service is released first
        emit(MainServiceEvent.StateStopSuccess)
        advanceUntilIdle()
        assertEquals(ConnectionState.Connecting, state.connection)
        assertTrue(vm.startStillWanted())
    }

    @Test
    fun aRefusedStartIsShown() = runTest(dispatcher) {
        vm.refresh()
        advanceUntilIdle()
        vm.toggleConnection()
        advanceUntilIdle()
        vm.onStartRejected()
        assertEquals(ConnectionState.Disconnected, state.connection)
        assertEquals(listOf(R.string.chapar_start_refused), platform.errors)
    }

    @Test
    fun aChangedBypassListIsAppliedAtOnceWhileConnected() = runTest(dispatcher) {
        bypass.chosen = setOf("com.bank")
        connected()

        vm.openBypass()
        advanceUntilIdle()
        vm.toggleBypassApp("com.bank") // the bank goes back into the VPN
        vm.saveBypass()
        runCurrent() // not advanceUntilIdle: that would also run the 45 s watchdog

        assertEquals(emptySet<String>(), bypass.chosen)
        assertEquals(1, platform.restarts.size)
        assertEquals(ConnectionState.Connecting, state.connection)
        emit(MainServiceEvent.StateStopSuccess)
        assertEquals(ConnectionState.Connecting, state.connection)
        emit(MainServiceEvent.StateStartSuccess)
        assertEquals(ConnectionState.Connected, state.connection)
    }

    @Test
    fun aBypassRestartWithNoDaemonEndsAsDisconnected() = runTest(dispatcher) {
        bypass.chosen = setOf("com.bank")
        connected()
        vm.openBypass()
        advanceUntilIdle()
        vm.toggleBypassApp("com.bank")
        vm.saveBypass()
        runCurrent()

        platform.restarts.single().invoke()
        runCurrent()
        assertEquals(ConnectionState.Disconnected, state.connection)
    }

    @Test
    fun anUnchangedBypassListDoesNotRestart() = runTest(dispatcher) {
        connected()
        vm.openBypass()
        advanceUntilIdle()
        vm.saveBypass()
        advanceUntilIdle()
        assertTrue(platform.restarts.isEmpty())
        assertEquals(ConnectionState.Connected, state.connection)
    }

    @Test
    fun aCancelledStartThatGoesThroughAnywayIsStopped() = runTest(dispatcher) {
        vm.refresh()
        advanceUntilIdle()
        vm.toggleConnection()
        advanceUntilIdle()
        vm.onStartRequested()
        vm.toggleConnection() // cancel
        assertEquals(ConnectionState.Disconnected, state.connection)
        assertEquals(1, platform.stops)

        // The stop reached the daemon before its start did.
        emit(MainServiceEvent.StateStartSuccess)
        assertEquals(2, platform.stops)
        assertEquals(ConnectionState.Disconnecting, state.connection)
        emit(MainServiceEvent.StateStopSuccess)
        assertEquals(ConnectionState.Disconnected, state.connection)

        // Later starts, for example from the quick-settings tile, are not touched.
        emit(MainServiceEvent.StateStartSuccess)
        assertEquals(ConnectionState.Connected, state.connection)
        assertEquals(2, platform.stops)
    }

    @Test
    fun aCancelBeforeTheStartWasSentDoesNotStopALaterStart() = runTest(dispatcher) {
        vm.refresh()
        advanceUntilIdle()
        vm.toggleConnection()
        vm.toggleConnection() // cancelled while the key was still being fetched
        advanceUntilIdle()
        emit(MainServiceEvent.StateStartSuccess)
        assertEquals(ConnectionState.Connected, state.connection)
        assertEquals(1, platform.stops)
    }

    @Test
    fun connectRightAfterACancelIsNotTakenBack() = runTest(dispatcher) {
        vm.refresh()
        advanceUntilIdle()
        serverDown = true
        vm.toggleConnection()
        runCurrent() // the first Connect fails and waits before it asks the server again
        vm.toggleConnection() // cancel
        serverDown = false
        vm.toggleConnection() // and connect again at once, before the cancelled one has ended
        advanceUntilIdle()
        assertEquals(ConnectionState.Connecting, state.connection)
        assertTrue(vm.startStillWanted())
    }

    @Test
    fun aMalformedAccountAnswerDoesNotCrashTheScreen() = runTest(dispatcher) {
        routes["GET" to "/api/v1/me"] = 200 to me.replace("\"used_bytes\":0", "\"used_bytes\":\"n/a\"")
        vm.refresh()
        advanceUntilIdle()
        val account = state.account as AccountState.SignedIn
        assertNull(account.info)
        assertEquals("sunrise_42", account.nickname)
    }

    @Test
    fun refusedLinksAreNamedInTheReport() = runTest(dispatcher) {
        routes["POST" to "/api/v1/connect"] = 200 to bothModes.replace("security=reality", "security=none")
        vm.refresh()
        advanceUntilIdle()
        vm.toggleConnection()
        advanceUntilIdle()
        assertEquals(ConnectionState.Disconnected, state.connection)
        assertTrue(lastReportLine().endsWith("link_refused"), lastReportLine())
        assertEquals(listOf(R.string.chapar_connect_failed), platform.errors)
    }

    // ---- "Send a message" (D-056)

    private fun TestScope.signedIn() {
        vm.refresh()
        advanceUntilIdle()
    }

    @Test
    fun aMessageIsSentAndTheDialogCloses() = runTest(dispatcher) {
        signedIn()
        vm.openFeedback()
        vm.setFeedbackKind(FeedbackKind.IDEA)
        vm.setFeedbackText("  یک پیشنهاد  ")
        assertTrue(state.feedback!!.canSend)
        vm.sendFeedback()
        advanceUntilIdle()

        assertNull(state.feedback)
        assertEquals(listOf(R.string.chapar_feedback_sent), platform.successes)
        val body = com.google.gson.JsonParser.parseString(sentFeedback.single()).asJsonObject
        assertEquals("idea", body["kind"].asString)
        assertEquals("یک پیشنهاد", body["message"].asString)
        assertTrue(!body.has("report")) // only when the user ticks the box
    }

    @Test
    fun theReportIsAttachedOnlyWhenChosen() = runTest(dispatcher) {
        signedIn()
        diagnosticsStore.lines = listOf("2026-10-27 10:00:00 UTC  Connected · Iran")
        vm.openFeedback()
        vm.setFeedbackText("help")
        vm.setFeedbackReport(true)
        vm.sendFeedback()
        advanceUntilIdle()

        val body = com.google.gson.JsonParser.parseString(sentFeedback.single()).asJsonObject
        val report = body["report"].asString
        assertTrue(report.startsWith("Chapar ") && report.endsWith("Connected · Iran"), report)
    }

    @Test
    fun anEmptyMessageCannotBeSentAndTextIsCapped() = runTest(dispatcher) {
        signedIn()
        vm.openFeedback()
        vm.setFeedbackText("   ")
        vm.sendFeedback()
        advanceUntilIdle()
        assertTrue(sentFeedback.isEmpty())

        vm.setFeedbackText("x".repeat(FeedbackState.MAX_TEXT + 50))
        assertEquals(FeedbackState.MAX_TEXT, state.feedback!!.text.length)
    }

    @Test
    fun theDailyLimitKeepsTheDialogOpenWithAMessage() = runTest(dispatcher) {
        routes["POST" to "/api/v1/feedback"] = 429 to """{"error":"feedback_limit"}"""
        signedIn()
        vm.openFeedback()
        vm.setFeedbackText("again")
        vm.sendFeedback()
        advanceUntilIdle()

        assertEquals(FeedbackState(text = "again"), state.feedback) // kept, no longer sending
        assertEquals(listOf(R.string.chapar_error_feedback_limit), platform.errors)
    }

    @Test
    fun anEndedSessionSignsOutInsteadOfSending() = runTest(dispatcher) {
        routes["POST" to "/api/v1/feedback"] = 401 to """{"error":"signed_out"}"""
        signedIn()
        vm.openFeedback()
        vm.setFeedbackText("hi")
        vm.sendFeedback()
        advanceUntilIdle()

        assertNull(state.feedback)
        assertEquals(AccountState.SignedOut, state.account)
    }

    @Test
    fun longReportsKeepTheirNewestWholeLines() {
        val report = (1..200).joinToString("\n") { "line $it ".padEnd(40, '.') }
        val trimmed = FeedbackState.trimReport(report, 400)
        assertTrue(trimmed.length <= 400)
        assertTrue(trimmed.startsWith("line ") && trimmed.endsWith(report.lines().last()))
        assertEquals("short", FeedbackState.trimReport("short", 400))
    }

    @Test
    fun usageIsFormattedInTheScreensLanguage() {
        val info = AccountInfo("n", "active", 0, 5L * 1024 * 1024 * 1024, "2026-11-01T00:00:00+00:00")
        assertEquals("5.0", ChaparAccount.gigabytesLeft(info))
        assertEquals("1 Nov", ChaparAccount.resetDay(info))
        val persian = java.util.Locale.forLanguageTag("fa")
        assertEquals("۵٫۰", ChaparAccount.gigabytesLeft(info, persian))
        assertTrue(ChaparAccount.resetDay(info, persian).startsWith("۱ "), ChaparAccount.resetDay(info, persian))
    }

    @Test
    fun theAppsPageShowsChosenAppsFirstAndSearchesBothGroups() {
        val page = BypassState(
            apps = listOf(InstalledApp("a.app", "Alpha"), InstalledApp("b.app", "Beta"), InstalledApp("c.app", "Gamma")),
            selected = setOf("b.app"),
            loading = false,
        )
        assertEquals(listOf("b.app"), page.visibleChosen.map { it.packageName })
        assertEquals(listOf("a.app", "c.app"), page.visibleOthers.map { it.packageName })
        val searched = page.copy(filter = "gam")
        assertEquals(emptyList<InstalledApp>(), searched.visibleChosen)
        assertEquals(listOf("c.app"), searched.visibleOthers.map { it.packageName })
    }

    @Test
    fun clearAllEmptiesTheListOnceSaved() = runTest(dispatcher) {
        bypass.chosen = setOf("com.bank")
        vm.openBypass()
        advanceUntilIdle()
        vm.clearBypass()
        assertEquals(emptySet<String>(), state.bypass!!.selected)
        assertEquals(setOf("com.bank"), bypass.chosen) // nothing is stored before Save
        vm.saveBypass()
        runCurrent()
        assertEquals(emptySet<String>(), bypass.chosen)
    }

    @Test
    fun languagesMapToUpstreamCodes() {
        assertEquals(ChaparLanguage.PERSIAN, ChaparLanguage.fromCode("fa"))
        assertEquals(ChaparLanguage.ENGLISH, ChaparLanguage.fromCode("en"))
        assertEquals(ChaparLanguage.SYSTEM, ChaparLanguage.fromCode(null))
        assertEquals(ChaparLanguage.SYSTEM, ChaparLanguage.fromCode("de"))
        assertEquals(AccountError.FEEDBACK_LIMIT, ChaparAccount.errorFor("feedback_limit"))
    }

    // ---- does the internet answer through the VPN (D-068)

    private fun TestScope.answerCheck(delayMillis: Long) =
        emit(MainServiceEvent.MeasureDelayResult(ConnectionTestResult(delayMillis), platform.checks.last()))

    @Test
    fun `a start is checked and the result reaches the screen`() = runTest(dispatcher) {
        connected()
        assertEquals(TunnelHealth.CHECKING, state.tunnel)
        answerCheck(120)
        assertEquals(TunnelHealth.OK, state.tunnel)
        assertEquals(0, platform.reloads)
    }

    @Test
    fun `a dead tunnel is reloaded once, then shown, and the VPN stays on`() = runTest(dispatcher) {
        connected()
        val stops = platform.stops
        answerCheck(-1)
        assertEquals(1, platform.reloads)
        emit(MainServiceEvent.StateStartSuccess)
        answerCheck(-1)
        assertEquals(TunnelHealth.DEAD, state.tunnel)
        assertEquals(ConnectionState.Connected, state.connection)
        assertEquals(1, platform.reloads)
        assertEquals(stops, platform.stops)
        vm.retryTunnelCheck()
        runCurrent()
        assertEquals(TunnelHealth.CHECKING, state.tunnel)
        answerCheck(90)
        assertEquals(TunnelHealth.OK, state.tunnel)
    }

    @Test
    fun `the rule is shown before the first Connect and agreeing connects`() = runTest(dispatcher) {
        rules.agreed = false
        vm.refresh()
        advanceUntilIdle()

        vm.toggleConnection()
        advanceUntilIdle()
        assertTrue(state.showRules)
        assertEquals(ConnectionState.Disconnected, state.connection)

        vm.closeRules()
        advanceUntilIdle()
        assertEquals(false, state.showRules)
        assertEquals(false, rules.agreed)
        assertEquals(ConnectionState.Disconnected, state.connection)

        vm.toggleConnection()
        runCurrent()
        vm.acceptRules()
        vm.acceptRules() // a double tap
        runCurrent()
        assertTrue(rules.agreed)
        assertEquals(false, state.showRules)
        assertEquals(ConnectionState.Connecting, state.connection)
    }
}

private class FakeRulesStore : RulesStore {
    var agreed = true
    override fun accepted() = agreed
    override fun accept() {
        agreed = true
    }
}
