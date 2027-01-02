package com.v2ray.ang.core

import android.app.Activity
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.os.Build
import android.os.ParcelFileDescriptor
import android.system.OsConstants
import androidx.core.content.ContextCompat
import com.v2ray.ang.AppConfig
import com.v2ray.ang.contracts.IDialerService
import com.v2ray.ang.contracts.ServiceControl
import com.v2ray.ang.dto.ConnectionTestResult
import com.v2ray.ang.dto.OutboundTrafficStat
import com.v2ray.ang.dto.TrafficTotals
import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.enums.BrowserDialerMode
import com.v2ray.ang.extension.delay
import com.v2ray.ang.extension.isNotNullEmpty
import com.v2ray.ang.handler.ChaparExit
import com.v2ray.ang.handler.MmkvManager
import com.v2ray.ang.handler.NotificationManager
import com.v2ray.ang.handler.SettingsManager
import com.v2ray.ang.helper.MessageHelper
import com.v2ray.ang.service.DialerNativeService
import com.v2ray.ang.service.DialerWebviewService
import com.v2ray.ang.service.NetworkMonitor
import com.v2ray.ang.util.LogUtil
import com.v2ray.ang.util.Utils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.ProcessFinder
import java.lang.ref.SoftReference
import java.net.InetSocketAddress
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicLong

object CoreServiceManager {

    private val coreController: CoreController = CoreNativeManager.newCoreController(CoreCallback())
    private val mMsgReceive = ReceiveMessageHandler()
    private var currentConfig: ProfileItem? = null
    private var processFinder: XrayProcessFinder? = null
    private var browserDialer: IDialerService? = null
    private var networkMonitor: NetworkMonitor? = null
    private val connectionTestScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var isReloading = false

    /** Chapar: bytes through the VPN since it started; the core's own counters go back to zero with every query. */
    private val sentBytes = AtomicLong()
    private val receivedBytes = AtomicLong()

    /** Chapar: a start is between registering the message receiver and the core's first launch returning. */
    @Volatile
    private var isStarting = false

    /**
     * Chapar: stopping and reloading the core run one at a time, in order, on this thread. A second reload
     * used to be dropped while one ran (the screen showed one mode while the core ran the other), and a stop
     * racing a handover reload left a core running without a service, so the next start failed silently.
     */
    private val lifecycle = Executors.newSingleThreadExecutor { Thread(it, "core-lifecycle").apply { isDaemon = true } }

    private enum class Reload { DONE, NOT_RUNNING, FAILED }

    /** Tun descriptor the core was started with, null in the proxy only and root run modes. */
    private var currentVpnInterface: ParcelFileDescriptor? = null

    var serviceControl: SoftReference<ServiceControl>? = null
        set(value) {
            field = value
            val service = value?.get()?.getService()
            CoreNativeManager.initCoreEnv(service)
            if (service != null && processFinder == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                processFinder = XrayProcessFinder(service)
                coreController.registerProcessFinder(processFinder)
            }
        }

    /**
     * Checks if the V2Ray service is running.
     * @return True if the service is running, false otherwise.
     */
    fun isRunning() = coreController.isRunning

    /**
     * Gets the name of the currently running server.
     * @return The name of the running server.
     */
    fun getRunningServerName() = currentConfig?.remarks.orEmpty()

    /**
     * Refer to the official documentation for [registerReceiver](https://developer.android.com/reference/androidx/core/content/ContextCompat#registerReceiver(android.content.Context,android.content.BroadcastReceiver,android.content.IntentFilter,int):
     * `registerReceiver(Context, BroadcastReceiver, IntentFilter, int)`.
     * Starts the V2Ray core service.
     */
    fun startCoreLoop(vpnInterface: ParcelFileDescriptor?): Boolean {
        val service = getService()
        if (service == null) {
            LogUtil.e(AppConfig.TAG, "StartCore-Manager: Service is null")
            return false
        }

        // Chapar: a stop that is still finishing (stopCoreLoop waits only so long) must end before this start.
        awaitLifecycle("start")
        if (isRunning()) {
            LogUtil.w(AppConfig.TAG, "StartCore-Manager: Core already running")
            // Chapar: tell the screen; it used to fall back to "not connected" with no message.
            MessageHelper.sendMsg2UI(service, AppConfig.MSG_STATE_START_FAILURE, "Core already running")
            return false
        }

        try {
            doStartCoreLoop(service, vpnInterface)
            return true
        } catch (e: Exception) {
            val message = e.message?.takeUnless { it.isBlank() } ?: e.javaClass.simpleName
            LogUtil.e(AppConfig.TAG, "StartCore-Manager: $message", e)
            MessageHelper.sendMsg2UI(service, AppConfig.MSG_STATE_START_FAILURE, message)
            NotificationManager.cancelNotification()
            return false
        }
    }

    @Throws(Exception::class)
    private fun doStartCoreLoop(service: Service, vpnInterface: ParcelFileDescriptor?) {
        val mFilter = IntentFilter(AppConfig.BROADCAST_ACTION_SERVICE)
        mFilter.addAction(Intent.ACTION_SCREEN_ON)
        mFilter.addAction(Intent.ACTION_SCREEN_OFF)
        mFilter.addAction(Intent.ACTION_USER_PRESENT)
        isStarting = true
        sentBytes.set(0)
        receivedBytes.set(0)
        try {
            ContextCompat.registerReceiver(service, mMsgReceive, mFilter, Utils.receiverFlags())

            currentVpnInterface = vpnInterface
            launchCore(service, vpnInterface)
        } finally {
            isStarting = false
        }
        startNetworkMonitor(service)
    }

    @Throws(Exception::class)
    private fun launchCore(service: Service, vpnInterface: ParcelFileDescriptor?, isReload: Boolean = false) {
        val guid = MmkvManager.getSelectServer() ?: error("No server selected")
        val config = MmkvManager.decodeServerConfig(guid) ?: error("Failed to decode server config")

        LogUtil.i(AppConfig.TAG, "StartCore-Manager: Starting core loop for ${config.remarks}")
        val result = CoreConfigManager.getV2rayConfig(service, guid)
        // Chapar: never log result.content; it holds the connection key.
        if (!result.status) {
            error(result.errorMessage.ifBlank { "Failed to get V2Ray config" })
        }

        currentConfig = config
        var tunFd = vpnInterface?.fd ?: 0
        val dialerMode = BrowserDialerMode.from(config.browserDialerMode)
        val dialerAddr = if (dialerMode != null) {
            "127.0.0.1:${Utils.findRandomFreePort()}"
        } else {
            ""
        }
        if (SettingsManager.isUsingHevTun()) {
            tunFd = 0
        }

        NotificationManager.showNotification(currentConfig)
        if (dialerAddr.isNotNullEmpty()) {
            CoreNativeManager.reconcileBrowserDialer(dialerAddr)
        }
        coreController.startLoop(result.content, tunFd)

        if (!isRunning()) {
            error("Core failed to start")
        }

        if (browserDialer != null) {
            browserDialer!!.stop()
            browserDialer = null
        }
        when (dialerMode) {
            BrowserDialerMode.OKHTTP -> {
                browserDialer = DialerNativeService()
                browserDialer!!.start(service, dialerAddr)
            }

            BrowserDialerMode.WEBVIEW -> {
                browserDialer = DialerWebviewService()
                browserDialer!!.start(service, dialerAddr)
            }

            else -> {}
        }

        if (!isReload) {
            MessageHelper.sendMsg2UI(service, AppConfig.MSG_STATE_START_SUCCESS, "")
        }
        NotificationManager.startSpeedNotification()
        LogUtil.i(AppConfig.TAG, "StartCore-Manager: Core started successfully")
    }

    /**
     * Stops the V2Ray core service.
     * Unregisters broadcast receivers, stops notifications, and shuts down plugins.
     * @return True if the core was stopped successfully, false otherwise.
     */
    fun stopCoreLoop(): Boolean {
        connectionTestScope.coroutineContext.cancelChildren()
        val service = getService() ?: return false

        networkMonitor?.unregister()
        networkMonitor = null
        currentVpnInterface = null

        // Chapar: the stop runs after any reload already queued, so a reload can never start a core after
        // it. "Stopped" is reported only once the core has stopped, or after STOP_WAIT_MS on this (main)
        // thread; a start waits for the rest. Before, it was reported at once and a quick Connect found the
        // old core still running.
        lifecycle.execute {
            if (isRunning()) {
                try {
                    coreController.stopLoop()
                } catch (e: Exception) {
                    // The core keeps running; the next start reports "already running" instead of failing silently.
                    LogUtil.e(AppConfig.TAG, "StartCore-Manager: Failed to stop V2Ray loop", e)
                }
            }
        }
        awaitLifecycle("stop")

        // Close existing browser dialer
        CoreNativeManager.reconcileBrowserDialer("")
        if (browserDialer != null) {
            browserDialer!!.stop()
            browserDialer = null
        }

        MessageHelper.sendMsg2UI(service, AppConfig.MSG_STATE_STOP_SUCCESS, "")
        NotificationManager.cancelNotification()

        try {
            service.unregisterReceiver(mMsgReceive)
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "StartCore-Manager: Failed to unregister receiver", e)
        }

        return true
    }

    /**
     * Subscribes to upstream network changes for whichever run mode is active.
     * All three services share this manager, so the tunnel recovers from a handover in proxy only
     * and root mode as well, not just behind the VPN interface.
     */
    private fun startNetworkMonitor(service: Service) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        if (networkMonitor != null) return

        val connectivity = service.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        networkMonitor = NetworkMonitor(
            connectivity = connectivity,
            onUnderlyingNetworksChanged = { networks -> serviceControl?.get()?.setUnderlyingNetworks(networks) },
            // Chapar: a finished handover is reported like any start, so the screen checks the tunnel again.
            onHandover = {
                if (reloadCore() == Reload.DONE) MessageHelper.sendMsg2UI(service, AppConfig.MSG_STATE_START_SUCCESS, "")
            },
        ).also { it.register() }
    }

    /**
     * Restarts the core in place after the upstream network changed: the service, the notification
     * and the VPN interface all stay up, so nothing of this is visible.
     *
     * The config is rebuilt on purpose, outbound server domains are resolved while building it and
     * an address resolved on a network that is gone can be unusable on the new one.
     *
     * Chapar: runs on the lifecycle thread and waits there behind any other reload or stop, then reads
     * the selected profile, so the last mode switch always wins. Blocks: never call it on the main thread.
     */
    private fun reloadCore(): Reload = lifecycle.submit<Reload> {
        val service = getService() ?: return@submit Reload.NOT_RUNNING
        if (!isRunning()) return@submit Reload.NOT_RUNNING

        try {
            val tunFd = currentVpnInterface

            isReloading = true
            connectionTestScope.coroutineContext.cancelChildren()
            LogUtil.i(AppConfig.TAG, "StartCore-Manager: Core reload start...")

            queryAllOutboundTrafficStats() // Chapar: the counters end with this core; keep them in the totals
            // Chapar: while no core runs, another app could take the local port and receive the tunnel's traffic
            // and login. So the tunnel rests meanwhile (the VPN interface stays up: traffic waits, it does not
            // leave another way), and the new core gets a new port and login, as with every start.
            val control = serviceControl?.get()
            val resting = control?.pauseTunnel() == true
            coreController.stopLoop()
            if (resting) SettingsManager.refreshRuntimeSocksPort()
            launchCore(service, tunFd, isReload = true)
            if (resting && !control.resumeTunnel()) error("The tunnel did not start again")

            LogUtil.i(AppConfig.TAG, "StartCore-Manager: Core reload finished")
            Reload.DONE
        } catch (e: Exception) {
            val message = e.message?.takeUnless { it.isBlank() } ?: e.javaClass.simpleName
            LogUtil.e(AppConfig.TAG, "StartCore-Manager: Failed to reload core: $message", e)
            MessageHelper.sendMsg2UI(service, AppConfig.MSG_STATE_START_FAILURE, message)
            Reload.FAILED
        } finally {
            isReloading = false
        }
    }.get()

    /**
     * Chapar: replaces the VPN interface while the core keeps running (ServiceControl.rebuildInterface). In the
     * same queue as reloads and stops, so it never works on an interface that another step is replacing. Only for
     * the separate packet tunnel: a core that reads the interface itself must be reloaded with the new one.
     */
    private fun rebuildInterface(): Reload = lifecycle.submit<Reload> {
        val control = serviceControl?.get() ?: return@submit Reload.NOT_RUNNING
        if (!isRunning() || currentVpnInterface == null) return@submit Reload.NOT_RUNNING
        val rebuilt = control.rebuildInterface()
        if (rebuilt == null) {
            MessageHelper.sendMsg2UI(control.getService(), AppConfig.MSG_STATE_START_FAILURE, "")
            return@submit Reload.FAILED
        }
        currentVpnInterface = rebuilt
        Reload.DONE
    }.get()

    /**
     * Chapar: waits until the stops and reloads queued so far have finished, at most [STOP_WAIT_MS] (it runs on
     * the main thread). A stop that takes longer still runs before anything queued after it.
     */
    private fun awaitLifecycle(phase: String) {
        try {
            lifecycle.submit {}.get(STOP_WAIT_MS, TimeUnit.MILLISECONDS)
        } catch (e: TimeoutException) {
            LogUtil.w(AppConfig.TAG, "StartCore-Manager: $phase: core stop or reload still running after ${STOP_WAIT_MS} ms")
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "StartCore-Manager: $phase: waiting for the core lifecycle failed", e)
        }
    }

    private const val STOP_WAIT_MS = 3_000L

    /**
     * Queries and resets all outbound traffic counters in one core call.
     * Go side format: tag,direction,value;tag,direction,value;
     */
    fun queryAllOutboundTrafficStats(): List<OutboundTrafficStat> {
        // The stats manager is gone once the core stops, querying it then reaches into freed state.
        if (!isRunning()) return emptyList()

        val payload = coreController.queryAllOutboundTrafficStats()

        val result = ArrayList<OutboundTrafficStat>()

        payload.split(';').forEach { entry ->
            if (entry.isBlank()) return@forEach

            val parts = entry.split(',', limit = 3)
            if (parts.size != 3) return@forEach

            val value = parts[2].toLongOrNull() ?: return@forEach

            // Chapar: totals for the home screen, whoever asked. Only what went through the VPN server.
            if (parts[0].startsWith(AppConfig.TAG_PROXY)) {
                when (parts[1]) {
                    AppConfig.UPLINK -> sentBytes.addAndGet(value)
                    AppConfig.DOWNLINK -> receivedBytes.addAndGet(value)
                }
            }

            result.add(
                OutboundTrafficStat(
                    tag = parts[0],
                    direction = parts[1],
                    value = value,
                )
            )
        }
//        LogUtil.d(AppConfig.TAG, "Queried outbound traffic stats: $result")
        return result
    }

    /**
     * Chapar: answers the home screen's question for the bytes moved so far. On the lifecycle thread, because
     * reading the counters of a core that is being stopped reaches into freed state. No answer without a core.
     */
    private fun sendTraffic() {
        if (isReloading) return // the next question, a second later, gets an answer
        lifecycle.execute {
            val service = getService() ?: return@execute
            if (!isRunning()) return@execute
            try {
                queryAllOutboundTrafficStats()
                MessageHelper.sendMsg2UI(service, AppConfig.MSG_TRAFFIC_RESULT, TrafficTotals(sentBytes.get(), receivedBytes.get()))
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "StartCore-Manager: Failed to read the traffic counters", e)
            }
        }
    }

    /**
     * Measures the connection delay for the current V2Ray configuration.
     * Tests with primary URL first, then falls back to alternative URL if needed.
     */
    private fun measureV2rayDelay(requestId: String) {
        val service = getService() ?: return
        if (!isRunning() || isReloading) {
            MessageHelper.sendMsg2UI(service, AppConfig.MSG_MEASURE_DELAY_CANCEL, "", requestId)
            return
        }

        connectionTestScope.coroutineContext.cancelChildren()
        connectionTestScope.launch {
            val result = measureTunnel(
                SettingsManager.getDelayTestUrl(), SettingsManager.getDelayTestUrl(true), AppConfig.IRAN_TEST_URL
            ) { url ->
                ensureActive()
                coreController.measureDelay(url)
            }

            ensureActive()
            // Chapar: the result goes out first; the country lookup below must not delay "Connected".
            withContext(Dispatchers.Main.immediate) {
                if (isRunning()) {
                    MessageHelper.sendMsg2UI(service, AppConfig.MSG_MEASURE_DELAY_RESULT, result, requestId)
                } else {
                    MessageHelper.sendMsg2UI(service, AppConfig.MSG_MEASURE_DELAY_CANCEL, "", requestId)
                }
            }
            if (result.delayMillis >= 0) {
                val exit = ChaparExit.lookUp()
                ensureActive()
                MessageHelper.sendMsg2UI(service, AppConfig.MSG_EXIT_COUNTRY, exit)
            }
        }.invokeOnCompletion { cause ->
            if (cause is CancellationException) {
                MessageHelper.sendMsg2UI(service, AppConfig.MSG_MEASURE_DELAY_CANCEL, "", requestId)
            }
        }
    }

    /**
     * Gets the current service instance.
     * @return The current service instance, or null if not available.
     */
    private fun getService(): Service? {
        return serviceControl?.get()?.getService()
    }

    /**
     * Core callback handler implementation for handling V2Ray core events.
     * Handles startup, shutdown, socket protection, and status emission.
     */
    private class CoreCallback : CoreCallbackHandler {
        /**
         * Called when V2Ray core starts up.
         * @return 0 for success, any other value for failure.
         */
        override fun startup(): Long {
            LogUtil.i(AppConfig.TAG, "StartCore-Manager: CoreCallback startup")
            return 0
        }

        /**
         * Called when V2Ray core shuts down.
         * @return 0 for success, any other value for failure.
         */
        override fun shutdown(): Long {
            LogUtil.i(AppConfig.TAG, "StartCore-Manager: CoreCallback shutdown")
            return 0
        }

        /**
         * Called when V2Ray core emits status information.
         * @param l Status code.
         * @param s Status message.
         * @return Always returns 0.
         */
        override fun onEmitStatus(l: Long, s: String?): Long {
            LogUtil.i(AppConfig.TAG, "StartCore-Manager: CoreCallback onEmitStatus $s")
            return 0
        }
    }

    /**
     * Process finder implementation for Xray core.
     * Uses ConnectivityManager to find the owning UID of a connection based on network parameters.
     */
    private class XrayProcessFinder(context: Context) : ProcessFinder {
        private val cm: ConnectivityManager? = context.getSystemService(ConnectivityManager::class.java)

        override fun findProcessByConnection(network: String, srcIP: String, srcPort: Long, destIP: String, destPort: Long): Long {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return -1L
            if (cm == null) return -1L
            val proto = when (network) {
                "tcp" -> OsConstants.IPPROTO_TCP
                "udp" -> OsConstants.IPPROTO_UDP
                else -> return -1L
            }

            // Chapar: connection addresses are never logged (no destination logs, SECURITY.md).
            if (destIP.isBlank() || destPort == 0L) {
                return -1L
            }

            return try {
                val uid = cm.getConnectionOwnerUid(
                    proto,
                    InetSocketAddress(srcIP, srcPort.toInt()),
                    InetSocketAddress(destIP, destPort.toInt())
                ).toLong()

                uid
            } catch (_: Exception) {
                -1L
            }
        }
    }

    /**
     * Broadcast receiver for handling messages sent to the service.
     * Handles registration, service control, and screen events.
     */
    private class ReceiveMessageHandler : BroadcastReceiver() {
        /**
         * Handles received broadcast messages.
         * Processes service control messages and screen state changes.
         * @param ctx The context in which the receiver is running.
         * @param intent The intent being received.
         */
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val serviceControl = serviceControl?.get() ?: return
            when (intent?.getIntExtra("key", 0)) {
                AppConfig.MSG_REGISTER_CLIENT -> {
                    // Chapar: an ordered query asks whether a daemon is there at all (ChaparPlatform).
                    if (isOrderedBroadcast) resultCode = Activity.RESULT_OK
                    registerClientReply(isRunning(), isReloading, isStarting)?.let {
                        MessageHelper.sendMsg2UI(serviceControl.getService(), it, "")
                    }
                }

                AppConfig.MSG_UNREGISTER_CLIENT -> {
                    // nothing to do
                }

                AppConfig.MSG_STATE_START -> {
                    // nothing to do
                }

                AppConfig.MSG_STATE_STOP -> {
                    LogUtil.i(AppConfig.TAG, "StartCore-Manager: Stop service")
                    serviceControl.stopService()
                }

                AppConfig.MSG_STATE_RESTART -> {
                    LogUtil.i(AppConfig.TAG, "StartCore-Manager: Restart service")
                    // The UI and daemon run in separate processes, so acknowledge the active
                    // daemon before stopping it instead of relying on possibly stale UI state.
                    if (isOrderedBroadcast) resultCode = Activity.RESULT_OK

                    val pendingResult = goAsync()
                    CoroutineScope(Dispatchers.Default).launch {
                        try {
                            serviceControl.stopService()
                            delay(500L)
                            LauncherManager.startService(serviceControl.getService())
                        } finally {
                            pendingResult.finish()
                        }
                    }
                }

                AppConfig.MSG_STATE_REBUILD -> {
                    LogUtil.i(AppConfig.TAG, "StartCore-Manager: Rebuild the VPN interface")
                    if (isOrderedBroadcast) resultCode = Activity.RESULT_OK
                    val pendingResult = goAsync()
                    CoroutineScope(Dispatchers.Default).launch {
                        try {
                            if (SettingsManager.isUsingHevTun()) {
                                when (rebuildInterface()) {
                                    Reload.DONE -> MessageHelper.sendMsg2UI(serviceControl.getService(), AppConfig.MSG_STATE_START_SUCCESS, "")
                                    Reload.NOT_RUNNING -> MessageHelper.sendMsg2UI(serviceControl.getService(), AppConfig.MSG_STATE_NOT_RUNNING, "")
                                    Reload.FAILED -> Unit // reported; the traffic stays blocked
                                }
                            } else {
                                serviceControl.stopService()
                                delay(500L)
                                LauncherManager.startService(serviceControl.getService())
                            }
                        } finally {
                            pendingResult.finish()
                        }
                    }
                }

                AppConfig.MSG_STATE_RELOAD -> {
                    LogUtil.i(AppConfig.TAG, "StartCore-Manager: Reload with the selected profile")
                    val pendingResult = goAsync()
                    CoroutineScope(Dispatchers.Default).launch {
                        try {
                            // On failure reloadCore reports START_FAILURE and the VPN interface stays up without
                            // a core: traffic is blocked rather than sent over the real network (fail closed).
                            when (reloadCore()) {
                                Reload.DONE -> MessageHelper.sendMsg2UI(serviceControl.getService(), AppConfig.MSG_STATE_START_SUCCESS, "")
                                // Chapar: a switch that could not run must not leave the screen on the new mode.
                                Reload.NOT_RUNNING -> MessageHelper.sendMsg2UI(serviceControl.getService(), AppConfig.MSG_STATE_NOT_RUNNING, "")
                                Reload.FAILED -> Unit
                            }
                        } finally {
                            pendingResult.finish()
                        }
                    }
                }

                AppConfig.MSG_TRAFFIC -> {
                    if (isOrderedBroadcast) resultCode = Activity.RESULT_OK
                    sendTraffic()
                }

                AppConfig.MSG_MEASURE_DELAY -> {
                    if (isOrderedBroadcast) resultCode = Activity.RESULT_OK
                    measureV2rayDelay(intent.getStringExtra("content").orEmpty())
                }
            }

            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    LogUtil.i(AppConfig.TAG, "StartCore-Manager: Screen off")
                    NotificationManager.stopSpeedNotification()
                }

                Intent.ACTION_SCREEN_ON -> {
                    LogUtil.i(AppConfig.TAG, "StartCore-Manager: Screen on")
                    NotificationManager.startSpeedNotification()
                }
            }
        }
    }
}

/**
 * Chapar: the daemon's answer to the screen's state query (MSG_REGISTER_CLIENT), or null for no answer.
 * The message receiver is registered only from a start to a stop, so:
 * - running or reloading: running;
 * - starting (receiver registered, first launch not returned yet): no answer, the start's own result follows.
 *   Answering "running" would show Connected for a start that may still fail, and "failed" would show a
 *   false failure while the start is fine;
 * - otherwise the start finished but no core runs: a reload failed, the VPN interface is up (blocking traffic)
 *   and the start lock is held. Report the failure; the screen then stops the service before the next start
 *   instead of waiting 45 seconds for the start lock.
 */
internal fun registerClientReply(isRunning: Boolean, isReloading: Boolean, isStarting: Boolean): Int? = when {
    isRunning || isReloading -> AppConfig.MSG_STATE_RUNNING
    isStarting -> null
    else -> AppConfig.MSG_STATE_START_FAILURE
}
