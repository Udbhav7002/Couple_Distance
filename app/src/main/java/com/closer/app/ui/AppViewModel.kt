package com.closer.app.ui

import android.app.Activity
import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.closer.app.backend.AuthManager
import com.closer.app.backend.AuthState
import com.closer.app.backend.AuthValidator
import com.closer.app.backend.MemberInit
import com.closer.app.backend.PairingException
import com.closer.app.backend.QueuedOfflineException
import com.closer.app.data.AppThemeMode
import com.closer.app.data.CoupleState
import com.closer.app.data.DeepLinkParser
import com.closer.app.data.NudgeType
import com.closer.app.data.Pairing
import com.closer.app.data.ShareMode
import com.closer.app.data.WidgetSnapshot
import com.closer.app.di.Locator
import com.closer.app.location.ConnectionHealth
import com.closer.app.location.ConnectionMonitor
import com.closer.app.location.LiveModeService
import com.closer.app.location.LocationEngine
import com.closer.app.notify.ProximityChecker
import com.closer.app.refresh.Refresher
import com.closer.app.BuildConfig
import com.closer.app.util.AppUpdate
import com.closer.app.util.UpdateChecker
import com.closer.app.util.suspendRunCatching
import com.closer.app.widget.SpectaclesWidgetProvider
import com.closer.app.widget.WidgetMapper
import com.closer.app.widget.WidgetUpdater
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AuthAction { GOOGLE, EMAIL, RESET }

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val c = Locator.init(app)
    private val context: Application get() = getApplication()
    private val authManager: AuthManager = c.authManager

    val firebaseAvailable: Boolean get() = authManager.firebaseAvailable
    val authState: StateFlow<AuthState> = authManager.state

    val onboarded: StateFlow<Boolean> =
        c.settings.onboarded.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val pairing: StateFlow<Pairing?> =
        c.settings.pairing.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val hasPairing: StateFlow<Boolean?> =
        c.settings.pairing.map { it != null }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * Reactively switches between [LiveModeService]'s shared stream and a direct
     * backend stream as `observerActive` changes (no permanent duplicate listeners
     * or stale streams if Android restarts the service).
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val couple: StateFlow<CoupleState?> =
        combine(c.settings.pairing, c.settings.mode, c.coupleHub.observerActive) { p, mode, active ->
            Triple(p, mode, active)
        }.flatMapLatest { (p, mode, active) ->
            when {
                p == null -> flowOf(null)
                mode == ShareMode.LIVE && active -> c.coupleHub.state
                else -> c.backend.observeCouple(p.coupleId, p.uid).catch { emit(null) }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(10_000), null)

    val myName: StateFlow<String> =
        c.settings.myName.stateIn(viewModelScope, SharingStarted.Eagerly, "")
    val myColorIndex: StateFlow<Int> =
        c.settings.myColorIndex.stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    val myAvatarId: StateFlow<String?> =
        c.settings.myAvatarId.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val mode: StateFlow<ShareMode> =
        c.settings.mode.stateIn(viewModelScope, SharingStarted.Eagerly, ShareMode.LIVE)
    val nearAlerts: StateFlow<Boolean> =
        c.settings.nearAlerts.stateIn(viewModelScope, SharingStarted.Eagerly, true)
    val quietFrom: StateFlow<Int> =
        c.settings.quietFrom.stateIn(viewModelScope, SharingStarted.Eagerly, 23)
    val quietTo: StateFlow<Int> =
        c.settings.quietTo.stateIn(viewModelScope, SharingStarted.Eagerly, 7)
    val themeMode: StateFlow<AppThemeMode> =
        c.settings.themeMode.stateIn(viewModelScope, SharingStarted.Eagerly, AppThemeMode.SYSTEM)
    val widgetPromptDismissed: StateFlow<Boolean> =
        c.settings.widgetPromptDismissed.stateIn(viewModelScope, SharingStarted.Eagerly, true)
    val lastSyncAtMs: StateFlow<Long> = c.coupleHub.lastSyncAtMs

    val refreshing = MutableStateFlow(false)
    val lastError = MutableStateFlow<String?>(null)
    val statusNotice = MutableStateFlow<String?>(null)
    val authAction = MutableStateFlow<AuthAction?>(null)
    val authError = MutableStateFlow<String?>(null)
    val authNotice = MutableStateFlow<String?>(null)

    private val _pendingDeepLinkCode = MutableStateFlow<String?>(null)
    val pendingDeepLinkCode: StateFlow<String?> = _pendingDeepLinkCode.asStateFlow()

    val availableUpdate = MutableStateFlow<AppUpdate?>(null)
    val checkingUpdate = MutableStateFlow(false)

    private val diagnosticsRefreshTick = MutableStateFlow(0)
    private var activeRefreshJob: kotlinx.coroutines.Job? = null

    /** Polls system diagnostics ONLY while a UI collector is subscribed (zero background churn). */
    @OptIn(ExperimentalCoroutinesApi::class)
    val connectionHealth: StateFlow<ConnectionHealth> =
        combine(diagnosticsRefreshTick, lastSyncAtMs) { _, last -> last }
            .flatMapLatest { last ->
                flow {
                    while (true) {
                        emit(inspectHealth(last))
                        delay(5_000)
                    }
                }
            }.stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(2_000),
                inspectHealth(0L),
            )

    fun clearError() { lastError.value = null }
    fun clearNotice() { statusNotice.value = null }
    fun clearAuthFeedback() { authError.value = null; authNotice.value = null }

    fun dismissUpdate() {
        availableUpdate.value?.let { UpdateChecker.dismiss(context, it.version) }
        availableUpdate.value = null
    }

    fun openUpdate(update: AppUpdate): Boolean = UpdateChecker.openDownload(context, update)

    fun checkForUpdates(onFeedback: ((String) -> Unit)? = null) = viewModelScope.launch {
        checkingUpdate.value = true
        try {
            when (val res = UpdateChecker.check(context, BuildConfig.VERSION_NAME, force = true)) {
                is UpdateChecker.CheckResult.Available -> {
                    availableUpdate.value = res.update
                    onFeedback?.invoke("Update v${res.update.version} available")
                }
                UpdateChecker.CheckResult.UpToDate -> {
                    availableUpdate.value = null
                    onFeedback?.invoke("You're up to date (v${BuildConfig.VERSION_NAME})")
                }
                UpdateChecker.CheckResult.Failed -> {
                    onFeedback?.invoke("Could not check for updates")
                }
            }
        } finally {
            checkingUpdate.value = false
        }
    }
    fun consumeDeepLinkCode() {
        _pendingDeepLinkCode.value = null
        if (statusNotice.value?.startsWith("Invite code ") == true) {
            statusNotice.value = null
        }
    }

    init {
        viewModelScope.launch {
            val guest = c.settings.guestRelayMode.first()
            if (guest && !authManager.firebaseAvailable) {
                authManager.restoreGuestRelay()
            }
        }

        viewModelScope.launch {
            when (val res = UpdateChecker.check(context, BuildConfig.VERSION_NAME, force = false)) {
                is UpdateChecker.CheckResult.Available -> availableUpdate.value = res.update
                else -> Unit
            }
        }

        viewModelScope.launch {
            c.settings.themeMode.collect { mode ->
                c.snapshots.saveThemeMode(mode)
            }
        }

        // Auto-restore existing pairing when signing into a returning account, and
        // kick off startup refresh ONLY when actually authenticated & paired.
        viewModelScope.launch {
            authManager.state.collect { state ->
                if (state is AuthState.SignedIn) {
                    val user = state.user
                    if (c.settings.myName.first().isBlank() && !user.displayName.isNullOrBlank()) {
                        c.settings.setProfile(user.displayName.take(20), c.settings.myColorIndex.first())
                    }
                    if (c.settings.snapshotPairing() == null) {
                        val existingId = suspendRunCatching { c.backend.findExistingCoupleId(user.uid) }.getOrNull()
                        if (!existingId.isNullOrBlank()) {
                            c.settings.setPairing(Pairing(existingId, existingId, user.uid))
                            c.settings.setOnboarded(true)
                        }
                    }
                }
                if (state is AuthState.SignedIn || state == AuthState.GuestRelay) {
                    if (c.settings.snapshotPairing() != null) {
                        ensureLiveModeIfActive()
                        suspendRunCatching { Refresher.refresh(context) }
                    }
                }
            }
        }

        // Only update widgets & proximity alerts here when LiveModeService isn't already doing so,
        // and auto-start/stop LiveModeService as partner/mode/sharing change.
        viewModelScope.launch {
            combine(couple, mode, c.settings.sharingOn) { state, shareMode, sharing -> Triple(state, shareMode == ShareMode.LIVE, sharing) }
                .collect { (state, isLive, _) ->
                    if (state != null && !c.coupleHub.isObserverActive) {
                        c.coupleHub.publish(state)
                        val snap = WidgetMapper.fromState(state, isLive = isLive)
                        c.snapshots.save(snap)
                        WidgetUpdater.renderAll(context, snap)
                        ProximityChecker.check(c, state, snap)
                    }
                    ensureLiveModeIfActive(state)
                }
        }
    }

    private fun inspectHealth(lastSync: Long): ConnectionHealth =
        ConnectionMonitor.inspect(
            context = context,
            linkState = c.backend.linkState,
            usingFirebase = c.usingFirebase,
            pendingOutboxCount = c.backend.pendingOutboxCount,
            lastSyncAtMs = lastSync,
        )

    fun refreshDiagnostics() {
        diagnosticsRefreshTick.value += 1
    }

    fun flushOutboxAndRefresh() = viewModelScope.launch {
        refreshing.value = true
        val p = c.settings.snapshotPairing()
        if (p != null) {
            suspendRunCatching { c.backend.flushOutbox(p.coupleId, p.uid) }
        }
        suspendRunCatching { Refresher.refresh(context) }
            .onFailure { lastError.value = it.message ?: "Refresh failed" }
        refreshing.value = false
        refreshDiagnostics()
    }

    private suspend fun ensureLiveModeIfActive(stateHint: CoupleState? = null) {
        val pairing = c.settings.snapshotPairing()
        val live = c.settings.mode.first() == ShareMode.LIVE
        val sharing = c.settings.sharingOn.first()
        val state = stateHint ?: pairing?.let { couple.value ?: c.coupleHub.current(it.coupleId) }
        val hasPartner = if (state != null) {
            state.partner != null
        } else {
            pairing != null && LiveModeService.hasCachedPartner(c.snapshots.load())
        }
        val shouldRun = pairing != null && live && sharing && hasPartner && LocationEngine.hasPermission(context)
        if (shouldRun && !LiveModeService.isRunning) {
            LiveModeService.start(context)
        } else if (!shouldRun && LiveModeService.isRunning) {
            LiveModeService.stop(context)
        }
    }

    // ---- Deep link handling ----

    fun handleDeepLink(uriString: String?) {
        val code = DeepLinkParser.extractCodeFromUriString(uriString) ?: return
        viewModelScope.launch {
            if (c.settings.snapshotPairing() != null && c.settings.onboarded.first()) {
                statusNotice.value = "Already paired. Unpair in Settings first to join code $code."
            } else {
                // AuthScreen & OnboardingScreen already show InviteReadyBanner for _pendingDeepLinkCode.
                _pendingDeepLinkCode.value = code
            }
        }
    }

    // ---- Authentication ----

    fun signInWithGoogle(activity: Activity) = viewModelScope.launch {
        authError.value = null
        authNotice.value = null
        authAction.value = AuthAction.GOOGLE
        authManager.signInWithGoogle(activity)
            .onSuccess { user ->
                c.settings.setGuestRelayMode(false)
                if (!user.displayName.isNullOrBlank() && c.settings.myName.first().isBlank()) {
                    c.settings.setProfile(user.displayName.take(20), c.settings.myColorIndex.first())
                }
            }
            .onFailure { err ->
                authError.value = AuthValidator.friendlyAuthError(err)
            }
        authAction.value = null
    }

    fun signInWithEmail(email: String, password: String) = viewModelScope.launch {
        authError.value = null
        authNotice.value = null
        authAction.value = AuthAction.EMAIL
        authManager.signInWithEmail(email, password)
            .onSuccess { c.settings.setGuestRelayMode(false) }
            .onFailure { err -> authError.value = AuthValidator.friendlyAuthError(err) }
        authAction.value = null
    }

    fun signUpWithEmail(name: String, email: String, password: String, confirm: String) =
        viewModelScope.launch {
            authError.value = null
            authNotice.value = null
            authAction.value = AuthAction.EMAIL
            authManager.signUpWithEmail(name, email, password, confirm)
                .onSuccess { user ->
                    c.settings.setGuestRelayMode(false)
                    c.settings.setProfile(name.trim().take(20), c.settings.myColorIndex.first(), c.settings.myAvatarId.first())
                    if (!user.emailVerified) {
                        statusNotice.value = "Verification link sent to ${user.email}"
                    }
                }
                .onFailure { err -> authError.value = AuthValidator.friendlyAuthError(err) }
            authAction.value = null
        }

    fun sendPasswordReset(email: String) = viewModelScope.launch {
        authError.value = null
        authNotice.value = null
        authAction.value = AuthAction.RESET
        authManager.sendPasswordReset(email)
            .onSuccess { authNotice.value = "Password reset link sent to ${email.trim()}" }
            .onFailure { err -> authError.value = AuthValidator.friendlyAuthError(err) }
        authAction.value = null
    }

    fun continueWithLocalRelay() = viewModelScope.launch {
        authError.value = null
        authNotice.value = null
        c.settings.setGuestRelayMode(true)
        authManager.enterGuestRelay()
    }

    fun startWithName(name: String) = viewModelScope.launch {
        val clean = name.trim().take(20)
        if (clean.isEmpty()) return@launch
        authError.value = null
        authNotice.value = null
        c.settings.setProfile(clean, c.settings.myColorIndex.first(), c.settings.myAvatarId.first())
        c.settings.setGuestRelayMode(true)
        authManager.enterGuestRelay()
    }

    fun dismissWidgetPrompt() = viewModelScope.launch {
        c.settings.setWidgetPromptDismissed(true)
    }

    fun openSignInFromGuest() = viewModelScope.launch {
        c.settings.setGuestRelayMode(false)
        authManager.leaveGuestRelay()
    }

    fun signOut() = viewModelScope.launch {
        lastError.value = null
        statusNotice.value = null
        authError.value = null
        authNotice.value = null
        _pendingDeepLinkCode.value = null
        activeRefreshJob?.cancel()
        val prevPairing = c.settings.snapshotPairing()
        LiveModeService.stop(context)
        c.coupleHub.clear()
        c.settings.clearAccountState()
        ProximityChecker.clearForCouple(context, prevPairing?.coupleId)
        c.snapshots.save(WidgetSnapshot())
        WidgetUpdater.renderAll(context)
        authManager.signOut()
    }

    /**
     * Enforces a tight 3-minute recent-login window BEFORE removing Firestore data
     * (Firebase allows 5 minutes), preventing wiped pairing data on a rejected delete.
     */
    fun deleteAccount(onDone: (Boolean) -> Unit) = viewModelScope.launch {
        lastError.value = null
        if (authManager.firebaseAvailable && authManager.requiresRecentLogin(maxAgeMs = 3 * 60_000L)) {
            lastError.value = "For your security, please sign out and sign back in before deleting your account."
            onDone(false)
            return@launch
        }
        val p = c.settings.snapshotPairing()
        val uid = authManager.currentUser()?.uid ?: p?.uid
        // In Firebase mode, delete Firestore data while request.auth is still valid
        // (gated above by a 3-min recent-login window vs Firebase's 5-min limit).
        if (uid != null && authManager.firebaseAvailable) {
            suspendRunCatching { c.backend.deleteUserData(p?.coupleId, uid) }
        }
        val result = authManager.deleteAccount()
        result.onSuccess {
            activeRefreshJob?.cancel()
            LiveModeService.stop(context)
            c.coupleHub.clear()
            c.settings.clearAccountState()
            ProximityChecker.clearForCouple(context, p?.coupleId)
            c.snapshots.save(WidgetSnapshot())
            WidgetUpdater.renderAll(context)
            statusNotice.value = null
            authError.value = null
            authNotice.value = null
            _pendingDeepLinkCode.value = null
            if (uid != null && !authManager.firebaseAvailable) {
                suspendRunCatching { c.backend.deleteUserData(p?.coupleId, uid) }
            }
            onDone(true)
        }.onFailure { err ->
            lastError.value = AuthValidator.friendlyAuthError(err)
            onDone(false)
        }
    }

    // ---- Couple pairing ----

    fun createCouple(name: String, colorIndex: Int, avatarId: String? = myAvatarId.value, onDone: () -> Unit) =
        viewModelScope.launch {
            lastError.value = null
            try {
                val created = suspendRunCatching {
                    val uid = c.backend.ensureAuth()
                    val state = c.backend.createCouple(MemberInit(name, colorIndex, avatarId))
                    c.coupleHub.publish(state)
                    c.settings.setProfile(name, colorIndex, avatarId)
                    c.settings.setPairing(Pairing(state.coupleId, state.code, uid))
                    c.settings.setOnboarded()
                    state
                }.onFailure { lastError.value = it.message ?: "Could not create the couple" }.getOrNull()
                if (created != null) {
                    ensureLiveModeIfActive(created)
                    suspendRunCatching { Refresher.refresh(context) }
                }
            } finally {
                onDone()
            }
        }

    fun joinCouple(
        code: String,
        name: String,
        colorIndex: Int,
        avatarId: String? = myAvatarId.value,
        onDone: () -> Unit,
    ) = viewModelScope.launch {
        lastError.value = null
        try {
            val joined = suspendRunCatching {
                val uid = c.backend.ensureAuth()
                val state = c.backend.joinCouple(code, MemberInit(name, colorIndex, avatarId))
                c.coupleHub.publish(state)
                c.settings.setProfile(name, colorIndex, avatarId)
                c.settings.setPairing(Pairing(state.coupleId, state.code, uid))
                c.settings.setOnboarded()
                consumeDeepLinkCode()
                state
            }.onFailure {
                lastError.value =
                    if (it is PairingException) it.message else (it.message ?: "Could not join")
            }.getOrNull()
            if (joined != null) {
                ensureLiveModeIfActive(joined)
                suspendRunCatching { Refresher.refresh(context) }
            }
        } finally {
            onDone()
        }
    }

    fun refresh() {
        activeRefreshJob?.cancel()
        activeRefreshJob = viewModelScope.launch {
            lastError.value = null
            refreshing.value = true
            try {
                suspendRunCatching { Refresher.refresh(context) }
                    .onFailure { lastError.value = it.message ?: "Refresh failed" }
            } finally {
                refreshing.value = false
                refreshDiagnostics()
            }
        }
    }

    fun setRadius(radiusM: Int) = viewModelScope.launch {
        lastError.value = null
        couple.value?.let {
            suspendRunCatching { c.backend.setRadius(it.coupleId, radiusM) }
                .onFailure { e -> handleWriteFailure(e, "Could not update nearby radius") }
        }
    }

    fun setMode(newMode: ShareMode) = viewModelScope.launch {
        lastError.value = null
        if (newMode == ShareMode.LIVE && !LocationEngine.hasPermission(context)) {
            lastError.value = "Live mode needs location permission"
            refreshDiagnostics()
            return@launch
        }
        c.settings.setMode(newMode)
        if (newMode == ShareMode.LIVE) {
            ensureLiveModeIfActive()
        } else {
            LiveModeService.stop(context)
        }
        val cur = c.snapshots.load().copy(isLive = newMode == ShareMode.LIVE)
        c.snapshots.save(cur)
        WidgetUpdater.renderAll(context, cur)
        refreshDiagnostics()
    }

    fun setSharing(on: Boolean) = viewModelScope.launch {
        lastError.value = null
        c.settings.setSharing(on)
        if (on) ensureLiveModeIfActive() else LiveModeService.stop(context)
        couple.value?.let {
            suspendRunCatching { c.backend.setSharing(it.coupleId, it.me.uid, on) }
                .onFailure { e -> handleWriteFailure(e, "Could not update sharing") }
        }
    }

    /** Inline card + heart burst + haptic handle success feedback cleanly (snackbar only on offline/error). */
    fun sendNudge(type: NudgeType = NudgeType.MISS_YOU) = viewModelScope.launch {
        lastError.value = null
        couple.value?.let {
            suspendRunCatching { c.backend.nudge(it.coupleId, it.me.uid, type) }
                .onFailure { e -> handleWriteFailure(e, "Could not send ${type.label.lowercase()}") }
        }
    }

    private fun handleWriteFailure(error: Throwable, fallback: String) {
        if (error is QueuedOfflineException) {
            statusNotice.value = error.message
        } else {
            lastError.value = error.message ?: fallback
        }
        refreshDiagnostics()
    }

    fun setThemeMode(newTheme: AppThemeMode) = viewModelScope.launch {
        c.settings.setThemeMode(newTheme)
        c.snapshots.saveThemeMode(newTheme)
        WidgetUpdater.renderAll(context)
    }

    fun setNearAlerts(on: Boolean) = viewModelScope.launch { c.settings.setNearAlerts(on) }

    fun pinWidget(): Boolean {
        val mgr = AppWidgetManager.getInstance(context)
        val provider = ComponentName(context, SpectaclesWidgetProvider::class.java)
        if (!mgr.isRequestPinAppWidgetSupported) return false
        return mgr.requestPinAppWidget(provider, null, null)
    }

    fun setQuietHours(from: Int, to: Int) = viewModelScope.launch { c.settings.setQuietHours(from, to) }

    fun updateProfile(
        name: String,
        colorIndex: Int,
        avatarId: String? = myAvatarId.value,
        onResult: ((Boolean) -> Unit)? = null,
    ) = viewModelScope.launch {
        lastError.value = null
        c.settings.setProfile(name, colorIndex, avatarId)
        val activeCouple = couple.value
        if (activeCouple == null) {
            onResult?.invoke(true)
            return@launch
        }
        val res = suspendRunCatching { c.backend.updateMe(activeCouple.coupleId, activeCouple.me.uid, name, colorIndex, avatarId) }
        res.onFailure { e -> handleWriteFailure(e, "Could not update profile") }
        onResult?.invoke(res.isSuccess)
    }

    fun unpair() = viewModelScope.launch {
        lastError.value = null
        activeRefreshJob?.cancel()
        val p = c.settings.snapshotPairing()
        // Clear local state BEFORE awaiting remote unpair so observers never restart LiveModeService.
        LiveModeService.stop(context)
        c.coupleHub.clear()
        c.settings.setPairing(null)
        c.settings.setOnboarded(false)
        ProximityChecker.clearForCouple(context, p?.coupleId)
        c.snapshots.save(WidgetSnapshot())
        WidgetUpdater.renderAll(context)
        if (p != null) {
            suspendRunCatching { c.backend.unpair(p.coupleId, p.uid) }
        }
    }

    fun repairPairing() = viewModelScope.launch {
        lastError.value = null
        activeRefreshJob?.cancel()
        val p = c.settings.snapshotPairing()
        LiveModeService.stop(context)
        c.coupleHub.clear()
        c.settings.setPairing(null)
        c.settings.setOnboarded(false)
        ProximityChecker.clearForCouple(context, p?.coupleId)
        c.snapshots.save(WidgetSnapshot())
        WidgetUpdater.renderAll(context)
    }
}
