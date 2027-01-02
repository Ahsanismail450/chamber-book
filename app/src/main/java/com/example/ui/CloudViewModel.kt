package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.WakeelDiaryApp
import com.example.ads.AdConfig
import com.example.billing.EntitlementState
import com.example.billing.PlanCode
import com.example.cloud.AuthFlowResult
import com.example.cloud.AuthHelper
import com.example.cloud.ChamberRole
import com.example.cloud.CloudChamber
import com.example.cloud.CloudChamberInvite
import com.example.cloud.CloudChamberMember
import com.example.cloud.CloudPaymentRequest
import com.example.cloud.CloudSubscription
import com.example.cloud.CloudSyncSummary
import com.example.cloud.CloudUserProfile
import com.example.cloud.PaymentMethod
import com.example.data.SettingsEntity
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Manages Firebase Auth session, Firestore subscriptions/entitlements, manual payment proof
 * requests, Admin Dashboard streams, and offline-first Room <-> Firestore synchronization.
 */
class CloudViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as WakeelDiaryApp).container
    private val cloudRepo = container.cloudRepository
    private val chamberRepo = container.chamberRepository
    private val localRepo = container.repository
    private val subManager = container.subscriptionManager
    val adMobManager = container.adMobManager

    private val _currentUser = MutableStateFlow<FirebaseUser?>(null)
    val currentUser: StateFlow<FirebaseUser?> = _currentUser.asStateFlow()

    private val _authInitialized = MutableStateFlow(false)
    val authInitialized: StateFlow<Boolean> = _authInitialized.asStateFlow()

    private val _authLoading = MutableStateFlow(false)
    val authLoading: StateFlow<Boolean> = _authLoading.asStateFlow()

    private val _authStatusText = MutableStateFlow<String?>(null)
    val authStatusText: StateFlow<String?> = _authStatusText.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _entitlement = MutableStateFlow(subManager.currentEntitlement())
    val entitlement: StateFlow<EntitlementState> = _entitlement.asStateFlow()

    private val _entitlementSynced = MutableStateFlow(false)
    val entitlementSynced: StateFlow<Boolean> = _entitlementSynced.asStateFlow()

    private val _showAds = MutableStateFlow(false)
    val showAds: StateFlow<Boolean> = _showAds.asStateFlow()

    private val _myPaymentRequests = MutableStateFlow<List<CloudPaymentRequest>>(emptyList())
    val myPaymentRequests: StateFlow<List<CloudPaymentRequest>> = _myPaymentRequests.asStateFlow()

    private val _adminPaymentRequests = MutableStateFlow<List<CloudPaymentRequest>>(emptyList())
    val adminPaymentRequests: StateFlow<List<CloudPaymentRequest>> = _adminPaymentRequests.asStateFlow()

    private val _adminUsers = MutableStateFlow<List<CloudUserProfile>>(emptyList())
    val adminUsers: StateFlow<List<CloudUserProfile>> = _adminUsers.asStateFlow()

    private val _adminSubscriptions = MutableStateFlow<Map<String, CloudSubscription>>(emptyMap())
    val adminSubscriptions: StateFlow<Map<String, CloudSubscription>> = _adminSubscriptions.asStateFlow()

    private val _myChamber = MutableStateFlow<CloudChamber?>(null)
    val myChamber: StateFlow<CloudChamber?> = _myChamber.asStateFlow()

    private val _chamberMembers = MutableStateFlow<List<CloudChamberMember>>(emptyList())
    val chamberMembers: StateFlow<List<CloudChamberMember>> = _chamberMembers.asStateFlow()

    private val _chamberInvites = MutableStateFlow<List<CloudChamberInvite>>(emptyList())
    val chamberInvites: StateFlow<List<CloudChamberInvite>> = _chamberInvites.asStateFlow()

    private val _chamberBusy = MutableStateFlow(false)
    val chamberBusy: StateFlow<Boolean> = _chamberBusy.asStateFlow()

    private val _syncSummary = MutableStateFlow(CloudSyncSummary())
    val syncSummary: StateFlow<CloudSyncSummary> = _syncSummary.asStateFlow()

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    private var userStreamJobs: List<Job> = emptyList()
    private var chamberDetailJobs: List<Job> = emptyList()
    private var adminStreamJobs: List<Job> = emptyList()
    private var observedChamberId: String? = null
    private var autoSignInJob: Job? = null
    private var interactiveSignInJob: Job? = null
    private var autoSignInAttempted = false
    private var activeUid: String? = null

    init {
        viewModelScope.launch {
            val cachedSettings = localRepo.getSettings()
            _entitlement.value = subManager.evaluate(
                planCodeRaw = cachedSettings.serverPlanCode,
                serverStatus = "ACTIVE",
                expiresAtMillis = cachedSettings.serverPlanExpiresAt,
                seatLimit = cachedSettings.serverSeatLimit,
            )
            _syncSummary.update { it.copy(lastSyncAtMillis = cachedSettings.lastCloudSyncAt) }
        }

        viewModelScope.launch {
            AuthHelper.authStateFlow().collect { user ->
                if (user != null) {
                    handleAuthenticatedUser(user)
                } else {
                    _currentUser.value = null
                    _authInitialized.value = true
                    if (activeUid != null) {
                        val previousUid = activeUid
                        activeUid = null
                        cancelAllListeners()
                        localRepo.clearAuthorizedCacheOnSignOut(previousUid)
                        _entitlement.value = subManager.currentEntitlement()
                        _entitlementSynced.value = false
                        reconcileAdEligibility()
                        _isAdmin.value = false
                        _myPaymentRequests.value = emptyList()
                        _adminPaymentRequests.value = emptyList()
                        _adminUsers.value = emptyList()
                        _adminSubscriptions.value = emptyMap()
                        clearChamberState()
                        _syncSummary.value = CloudSyncSummary()
                    }
                }
            }
        }
    }

    private fun handleAuthenticatedUser(user: FirebaseUser) {
        _currentUser.value = user
        _authInitialized.value = true
        _authError.value = null
        if (user.uid != activeUid) {
            activeUid = user.uid
            _entitlementSynced.value = false
            reconcileAdEligibility()
            cancelAllListeners()
            onUserAuthenticated(user)
        }
    }

    private fun reconcileAdEligibility() {
        val user = _currentUser.value
        val allowed = AdConfig.shouldShowAds(
            isAuthenticated = user != null,
            entitlementSynced = _entitlementSynced.value,
            entitlement = _entitlement.value,
        )
        _showAds.value = allowed
        adMobManager.updateEligibility(allowed = allowed, ownerUid = user?.uid)
    }

    fun emitNotice(message: String) {
        viewModelScope.launch { _toastMessage.emit(message) }
    }

    fun tryAutoSignIn(context: Context) {
        if (autoSignInAttempted || _currentUser.value != null || _authLoading.value) return
        if (interactiveSignInJob?.isActive == true) return
        autoSignInAttempted = true
        autoSignInJob = viewModelScope.launch {
            try {
                when (val result = AuthHelper.attemptAutoSignIn(context)) {
                    is AuthFlowResult.Success -> handleAuthenticatedUser(result.user)
                    is AuthFlowResult.Failure -> _authError.value = result.message
                    is AuthFlowResult.Cancelled -> Unit
                }
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    fun signInWithGoogle(context: Context) {
        if (interactiveSignInJob?.isActive == true) return
        autoSignInJob?.cancel()
        autoSignInJob = null
        interactiveSignInJob = viewModelScope.launch {
            _authLoading.value = true
            _authStatusText.value = "Opening Google Sign-In…"
            _authError.value = null
            try {
                when (
                    val result = AuthHelper.onGoogleSignInClicked(
                        context = context,
                        onStatusUpdate = { status -> _authStatusText.value = status },
                    )
                ) {
                    is AuthFlowResult.Success -> handleAuthenticatedUser(result.user)
                    is AuthFlowResult.Failure -> _authError.value = result.message
                    is AuthFlowResult.Cancelled -> Unit
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _authLoading.value = false
                _authStatusText.value = null
            }
        }
    }

    fun signOut(context: Context) {
        autoSignInJob?.cancel()
        autoSignInJob = null
        interactiveSignInJob?.cancel()
        interactiveSignInJob = null
        autoSignInAttempted = false
        viewModelScope.launch {
            val outgoingUid = activeUid ?: _currentUser.value?.uid
            cancelAllListeners()
            activeUid = null
            localRepo.clearAuthorizedCacheOnSignOut(outgoingUid)
            _entitlement.value = subManager.currentEntitlement()
            _entitlementSynced.value = false
            _showAds.value = false
            adMobManager.updateEligibility(allowed = false, ownerUid = null)
            clearChamberState()
            _syncSummary.value = CloudSyncSummary()
            AuthHelper.signOut(context)
            _toastMessage.emit("Signed out safely. Server-synced cache cleared from this device.")
        }
    }

    private fun onUserAuthenticated(user: FirebaseUser) {
        viewModelScope.launch {
            // 1. Bind local instant cache strictly to this authenticated user BEFORE any reads/syncs.
            val switchedAccount = localRepo.bindAuthenticatedOwner(user.uid)
            val localSettings = localRepo.getSettings()
            if (switchedAccount) {
                _entitlement.value = subManager.currentEntitlement()
                _syncSummary.value = CloudSyncSummary()
            } else {
                _entitlement.value = subManager.evaluate(
                    planCodeRaw = localSettings.serverPlanCode,
                    serverStatus = "ACTIVE",
                    expiresAtMillis = localSettings.serverPlanExpiresAt,
                    seatLimit = localSettings.serverSeatLimit,
                )
                _syncSummary.update { it.copy(lastSyncAtMillis = localSettings.lastCloudSyncAt) }
            }

            val repo = cloudRepo ?: return@launch
            val profileResult = repo.ensureUserProfile(user, localSettings)
            profileResult.onSuccess { profile ->
                // Populate lawyerName automatically on first sign-in if local profile is blank
                if (localSettings.lawyerName.isBlank()) {
                    val autoName = profile.lawyerName.ifBlank { user.displayName.orEmpty() }
                    if (autoName.isNotBlank()) {
                        localRepo.updateSettings {
                            it.copy(
                                lawyerName = autoName,
                                lawyerEmail = it.lawyerEmail.ifBlank { user.email.orEmpty() },
                                chamberName = it.chamberName.ifBlank { profile.chamberName },
                                barLicenseNo = it.barLicenseNo.ifBlank { profile.barCouncilNo },
                                lawyerCity = it.lawyerCity.ifBlank { profile.city },
                                lawyerPhone = it.lawyerPhone.ifBlank { profile.phone },
                            )
                        }
                    }
                } else if (localSettings.lawyerEmail.isBlank() && !user.email.isNullOrBlank()) {
                    localRepo.updateSettings { it.copy(lawyerEmail = user.email.orEmpty()) }
                }
            }

            // Refresh pending count strictly for this owner
            val pendingCount = runCatching { localRepo.getPendingSyncCasesForOwner(user.uid).size }.getOrDefault(0)
            _syncSummary.update { it.copy(pendingCount = pendingCount) }

            val adminFlag = repo.checkIsAdmin(user)
            _isAdmin.value = adminFlag
            if (adminFlag) {
                attachAdminListeners()
            }

            // Quietly reconcile instant local cache with server-authorized dataset
            syncNow(silent = true)
        }

        val repo = cloudRepo ?: return
        // Attach owner listeners
        val subJob = viewModelScope.launch {
            repo.observeSubscription(user.uid)
                .catch { err ->
                    val code = generateSequence(err) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()?.code
                    if (code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        _entitlement.value = subManager.currentEntitlement()
                        _entitlementSynced.value = false
                        reconcileAdEligibility()
                    }
                    if (code != null) _toastMessage.emit("Subscription sync error: ${code.name}")
                }
                .collect { sub ->
                    val evaluated = subManager.evaluate(
                        planCodeRaw = sub?.planCode ?: PlanCode.FREE.code,
                        serverStatus = sub?.status ?: "ACTIVE",
                        expiresAtMillis = sub?.endsAtMillis ?: 0L,
                        seatLimit = sub?.seatLimit ?: 1,
                    )
                    _entitlement.value = evaluated
                    _entitlementSynced.value = true
                    reconcileAdEligibility()
                    localRepo.updateSettings {
                        it.copy(
                            serverPlanCode = evaluated.planCode.code,
                            serverPlanExpiresAt = evaluated.expiresAtMillis,
                            serverSeatLimit = evaluated.seatLimit,
                        )
                    }
                }
        }
        val reqJob = viewModelScope.launch {
            repo.observeMyPaymentRequests(user.uid)
                .catch { emit(emptyList()) }
                .collect { _myPaymentRequests.value = it }
        }
        val chRepo = chamberRepo
        val chamberJob = if (chRepo != null) {
            viewModelScope.launch {
                chRepo.observeMyChambers(user.uid)
                    .catch { emit(emptyList()) }
                    .collect { chambers ->
                        val active = chambers.firstOrNull()
                        _myChamber.value = active
                        if (active?.id != observedChamberId) {
                            attachChamberDetailListeners(active, user.uid)
                        }
                    }
            }
        } else null
        userStreamJobs = listOfNotNull(subJob, reqJob, chamberJob)
    }

    private fun attachChamberDetailListeners(chamber: CloudChamber?, currentUid: String) {
        chamberDetailJobs.forEach { it.cancel() }
        chamberDetailJobs = emptyList()
        observedChamberId = chamber?.id
        val chRepo = chamberRepo ?: return
        if (chamber == null) {
            _chamberMembers.value = emptyList()
            _chamberInvites.value = emptyList()
            return
        }
        val mJob = viewModelScope.launch {
            chRepo.observeMembers(chamber.id)
                .catch { emit(emptyList()) }
                .collect { _chamberMembers.value = it }
        }
        val iJob = if (chamber.ownerUid == currentUid) {
            viewModelScope.launch {
                chRepo.observeMyInvites(currentUid)
                    .catch { emit(emptyList()) }
                    .collect { list ->
                        _chamberInvites.value = list.filter { it.chamberId == chamber.id }
                    }
            }
        } else {
            _chamberInvites.value = emptyList()
            null
        }
        chamberDetailJobs = listOfNotNull(mJob, iJob)
    }

    private fun clearChamberState() {
        chamberDetailJobs.forEach { it.cancel() }
        chamberDetailJobs = emptyList()
        observedChamberId = null
        _myChamber.value = null
        _chamberMembers.value = emptyList()
        _chamberInvites.value = emptyList()
        _chamberBusy.value = false
    }

    private fun attachAdminListeners() {
        val repo = cloudRepo ?: return
        adminStreamJobs.forEach { it.cancel() }
        val rJob = viewModelScope.launch {
            repo.observeAllPaymentRequestsForAdmin()
                .catch { emit(emptyList()) }
                .collect { _adminPaymentRequests.value = it }
        }
        val uJob = viewModelScope.launch {
            repo.observeAllUsersForAdmin()
                .catch { emit(emptyList()) }
                .collect { _adminUsers.value = it }
        }
        val sJob = viewModelScope.launch {
            repo.observeAllSubscriptionsForAdmin()
                .catch { emit(emptyMap()) }
                .collect { _adminSubscriptions.value = it }
        }
        adminStreamJobs = listOf(rJob, uJob, sJob)
    }

    fun syncProfileToCloud(settings: SettingsEntity) {
        val user = _currentUser.value ?: return
        val repo = cloudRepo ?: return
        viewModelScope.launch {
            repo.updateUserProfileFromSettings(user.uid, settings, user.displayName.orEmpty())
        }
    }

    fun syncNow(silent: Boolean = false) {
        val user = _currentUser.value ?: run {
            if (!silent) viewModelScope.launch { _toastMessage.emit("Please sign in with Google to sync.") }
            return
        }
        val repo = cloudRepo ?: run {
            if (!silent) viewModelScope.launch { _toastMessage.emit("Cloud database is not configured in this build.") }
            return
        }
        if (_syncSummary.value.isSyncing) return
        viewModelScope.launch {
            val localSettings = localRepo.getSettings()
            val cursor = if (localSettings.activeUserUid == user.uid) localSettings.lastCloudSyncAt else 0L
            _syncSummary.update { it.copy(isSyncing = true, errorMessage = null) }
            val result = repo.syncCasesWithRoom(
                uid = user.uid,
                localRepo = localRepo,
                lastSyncAtMillis = cursor,
            )
            result.onSuccess { (pushed, pulled) ->
                val now = System.currentTimeMillis()
                localRepo.updateSettings { it.copy(activeUserUid = user.uid, lastCloudSyncAt = now) }
                val remaining = runCatching { localRepo.getPendingSyncCasesForOwner(user.uid).size }.getOrDefault(0)
                _syncSummary.value = CloudSyncSummary(
                    isSyncing = false,
                    lastSyncAtMillis = now,
                    pendingCount = remaining,
                    pushedCount = pushed,
                    pulledCount = pulled,
                    errorMessage = null,
                )
                if (!silent) {
                    _toastMessage.emit("Cloud sync complete · ↑$pushed pushed, ↓$pulled pulled")
                }
            }.onFailure { err ->
                val msg = err.message ?: "Sync failed. Local cache stays safe."
                if (msg.contains("Access denied", ignoreCase = true)) {
                    localRepo.updateSettings {
                        it.copy(
                            serverPlanCode = "FREE",
                            serverPlanExpiresAt = 0L,
                            serverSeatLimit = 1,
                        )
                    }
                    _entitlement.value = subManager.currentEntitlement()
                    _entitlementSynced.value = false
                    reconcileAdEligibility()
                }
                _syncSummary.update { it.copy(isSyncing = false, errorMessage = msg) }
                if (!silent) _toastMessage.emit(msg)
            }
        }
    }

    fun submitPaymentRequest(
        planCode: PlanCode,
        method: PaymentMethod,
        referenceNo: String,
        proofNote: String,
        lawyerNameFallback: String,
        onComplete: (Boolean) -> Unit,
    ) {
        val user = _currentUser.value ?: run {
            onComplete(false)
            return
        }
        val repo = cloudRepo ?: run {
            viewModelScope.launch { _toastMessage.emit("Cloud database is not configured in this build.") }
            onComplete(false)
            return
        }
        viewModelScope.launch {
            repo.submitPaymentRequest(
                user = user,
                userName = lawyerNameFallback.ifBlank { user.displayName.orEmpty() },
                planCode = planCode,
                method = method,
                referenceNo = referenceNo,
                proofNote = proofNote,
            ).onSuccess {
                _toastMessage.emit("Payment proof submitted! Admin will review and activate your plan shortly.")
                onComplete(true)
            }.onFailure { err ->
                _toastMessage.emit(err.message ?: "Could not submit payment request.")
                onComplete(false)
            }
        }
    }

    fun approvePaymentRequest(request: CloudPaymentRequest, reviewNote: String = "") {
        val adminEmail = _currentUser.value?.email.orEmpty()
        val repo = cloudRepo ?: return
        if (!_isAdmin.value || adminEmail.isBlank()) return
        viewModelScope.launch {
            repo.approvePaymentRequestAdmin(
                request = request,
                adminEmail = adminEmail,
                reviewNote = reviewNote.ifBlank { "Payment verified and plan activated." },
            ).onSuccess {
                _toastMessage.emit("Approved ${request.userName} → ${PlanCode.fromCode(request.planCode).displayName}")
            }.onFailure { err ->
                _toastMessage.emit(err.message ?: "Approval failed.")
            }
        }
    }

    fun rejectPaymentRequest(request: CloudPaymentRequest, reviewNote: String) {
        val adminEmail = _currentUser.value?.email.orEmpty()
        val repo = cloudRepo ?: return
        if (!_isAdmin.value || adminEmail.isBlank()) return
        viewModelScope.launch {
            repo.rejectPaymentRequestAdmin(
                request = request,
                adminEmail = adminEmail,
                reviewNote = reviewNote,
            ).onSuccess {
                _toastMessage.emit("Marked payment request rejected.")
            }.onFailure { err ->
                _toastMessage.emit(err.message ?: "Rejection failed.")
            }
        }
    }

    fun assignPlanManually(targetUserId: String, planCode: PlanCode, daysValid: Int = 30) {
        val adminEmail = _currentUser.value?.email.orEmpty()
        val repo = cloudRepo ?: return
        if (!_isAdmin.value || adminEmail.isBlank()) return
        viewModelScope.launch {
            repo.assignPlanAdmin(targetUserId, planCode, daysValid, adminEmail)
                .onSuccess {
                    _toastMessage.emit("Updated plan to ${planCode.displayName}")
                }
                .onFailure { err ->
                    _toastMessage.emit(err.message ?: "Could not update plan.")
                }
        }
    }

    fun createChamber(
        name: String,
        city: String,
        displayNameFallback: String,
        onComplete: (Boolean) -> Unit = {},
    ) {
        val user = _currentUser.value ?: return onComplete(false)
        val chRepo = chamberRepo ?: return onComplete(false)
        val seatLimit = _entitlement.value.seatLimit.coerceAtLeast(5)
        if (!_entitlement.value.canUseSharedChamber) {
            viewModelScope.launch { _toastMessage.emit("Upgrade to Chamber Pack to create a multi-seat chamber.") }
            return onComplete(false)
        }
        viewModelScope.launch {
            _chamberBusy.value = true
            chRepo.createChamber(user, name, city, seatLimit, displayNameFallback)
                .onSuccess { chamber ->
                    _toastMessage.emit("Chamber \"${chamber.name}\" created with ${chamber.seatLimit} seats!")
                    onComplete(true)
                }
                .onFailure { err ->
                    _toastMessage.emit(err.message ?: "Could not create chamber.")
                    onComplete(false)
                }
            _chamberBusy.value = false
        }
    }

    fun updateChamberDetails(name: String, city: String, onComplete: (Boolean) -> Unit = {}) {
        val chamber = _myChamber.value ?: return onComplete(false)
        val chRepo = chamberRepo ?: return onComplete(false)
        viewModelScope.launch {
            _chamberBusy.value = true
            chRepo.updateChamberDetails(chamber.id, name, city)
                .onSuccess {
                    _toastMessage.emit("Chamber details updated.")
                    onComplete(true)
                }
                .onFailure { err ->
                    _toastMessage.emit(err.message ?: "Could not update chamber.")
                    onComplete(false)
                }
            _chamberBusy.value = false
        }
    }

    fun createChamberInvite(
        role: ChamberRole,
        inviteeEmail: String,
        onCreated: (CloudChamberInvite?) -> Unit = {},
    ) {
        val chamber = _myChamber.value ?: return onCreated(null)
        val chRepo = chamberRepo ?: return onCreated(null)
        viewModelScope.launch {
            _chamberBusy.value = true
            chRepo.createInvite(chamber, role, inviteeEmail)
                .onSuccess { invite ->
                    _toastMessage.emit("Invite code ${invite.code} created for ${role.label}.")
                    onCreated(invite)
                }
                .onFailure { err ->
                    _toastMessage.emit(err.message ?: "Could not create invite code.")
                    onCreated(null)
                }
            _chamberBusy.value = false
        }
    }

    fun revokeChamberInvite(code: String) {
        val chRepo = chamberRepo ?: return
        viewModelScope.launch {
            _chamberBusy.value = true
            chRepo.revokeInvite(code)
                .onSuccess { _toastMessage.emit("Invite code $code revoked.") }
                .onFailure { err -> _toastMessage.emit(err.message ?: "Could not revoke invite.") }
            _chamberBusy.value = false
        }
    }

    fun joinChamberWithCode(
        code: String,
        displayNameFallback: String,
        onComplete: (Boolean) -> Unit = {},
    ) {
        val user = _currentUser.value ?: return onComplete(false)
        val chRepo = chamberRepo ?: return onComplete(false)
        viewModelScope.launch {
            _chamberBusy.value = true
            chRepo.joinChamberWithCode(user, code, displayNameFallback)
                .onSuccess { chamberName ->
                    _toastMessage.emit("Joined $chamberName! Your seat is now active.")
                    onComplete(true)
                }
                .onFailure { err ->
                    _toastMessage.emit(err.message ?: "Could not join chamber.")
                    onComplete(false)
                }
            _chamberBusy.value = false
        }
    }

    fun updateChamberMemberRole(memberUid: String, newRole: ChamberRole) {
        val chamber = _myChamber.value ?: return
        val chRepo = chamberRepo ?: return
        viewModelScope.launch {
            _chamberBusy.value = true
            chRepo.updateMemberRole(chamber.id, memberUid, newRole)
                .onSuccess { _toastMessage.emit("Updated seat role to ${newRole.label}.") }
                .onFailure { err -> _toastMessage.emit(err.message ?: "Could not update role.") }
            _chamberBusy.value = false
        }
    }

    fun removeChamberMember(member: CloudChamberMember) {
        val chamber = _myChamber.value ?: return
        val chRepo = chamberRepo ?: return
        viewModelScope.launch {
            _chamberBusy.value = true
            chRepo.removeMember(chamber.id, chamber.ownerUid, member.uid)
                .onSuccess {
                    val label = member.displayName.ifBlank { member.email }.ifBlank { "Member" }
                    _toastMessage.emit("Removed $label. Seat is now open.")
                }
                .onFailure { err ->
                    _toastMessage.emit(err.message ?: "Could not remove member.")
                }
            _chamberBusy.value = false
        }
    }

    fun leaveChamber() {
        val chamber = _myChamber.value ?: return
        val user = _currentUser.value ?: return
        val chRepo = chamberRepo ?: return
        viewModelScope.launch {
            _chamberBusy.value = true
            chRepo.leaveChamber(chamber.id, user.uid, chamber.ownerUid)
                .onSuccess { _toastMessage.emit("Left ${chamber.name}.") }
                .onFailure { err -> _toastMessage.emit(err.message ?: "Could not leave chamber.") }
            _chamberBusy.value = false
        }
    }

    private fun cancelAllListeners() {
        userStreamJobs.forEach { it.cancel() }
        userStreamJobs = emptyList()
        chamberDetailJobs.forEach { it.cancel() }
        chamberDetailJobs = emptyList()
        observedChamberId = null
        adminStreamJobs.forEach { it.cancel() }
        adminStreamJobs = emptyList()
    }

    override fun onCleared() {
        super.onCleared()
        cancelAllListeners()
        adMobManager.clearAdState()
    }
}
