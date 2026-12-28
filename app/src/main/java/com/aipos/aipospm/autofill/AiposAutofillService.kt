package com.aipos.aipospm.autofill

import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.os.CancellationSignal
import android.service.autofill.AutofillService
import android.service.autofill.Dataset
import android.service.autofill.Field
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.InlinePresentation
import android.service.autofill.Presentations
import android.service.autofill.SaveCallback
import android.service.autofill.SaveInfo
import android.service.autofill.SaveRequest
import android.view.autofill.AutofillId
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import com.aipos.aipospm.R
import com.aipos.aipospm.data.AppDatabase
import com.aipos.aipospm.data.PasswordEntry
import com.aipos.aipospm.data.VaultPreferencesManager
import com.aipos.aipospm.security.CryptoManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Google Password Manager-style Android AutofillService for AIPOS Password Manager.
 *
 * Features:
 * - Android 11+ (API 30+) IME inline keyboard strip chips (matched credentials,
 *   2FA/TOTP codes for single & 6-box split OTP forms, strong password suggestions,
 *   and a pinned AIPOS Vault action chip)
 * - Multi-step login session continuity via AutofillSessionCache + FillContext domain fallback
 * - Smart SaveInfo suppression (never nags on already-saved credentials; toggleable in Settings)
 */
@RequiresApi(Build.VERSION_CODES.O)
class AiposAutofillService : AutofillService() {

    private val serviceScope = CoroutineScope(
        Dispatchers.IO + SupervisorJob() + CoroutineExceptionHandler { _, _ -> }
    )
    private val database by lazy { AppDatabase.getInstance(this) }
    private val cryptoManager by lazy { CryptoManager.shared }
    private val vaultPrefs by lazy { VaultPreferencesManager.getInstance(this) }

    override fun onCreate() {
        super.onCreate()
        AutofillSessionCache.ensureScreenOffObserver(this)
    }

    override fun onFillRequest(
        request: FillRequest,
        cancellationSignal: CancellationSignal,
        callback: FillCallback
    ) {
        val fillContexts = try {
            request.fillContexts
        } catch (_: Throwable) {
            runCatching { callback.onSuccess(null) }
            return
        }
        val structure = fillContexts.lastOrNull()?.structure ?: run {
            runCatching { callback.onSuccess(null) }
            return
        }

        // Never offer autofill chips or Save prompts inside AIPOS's own screens (#21)
        val callerPackage = structure.activityComponent?.packageName
        if (callerPackage == this.packageName) {
            runCatching { callback.onSuccess(null) }
            return
        }

        val isManualRequest = (request.flags and FillRequest.FLAG_MANUAL_REQUEST) != 0

        val fillJob = serviceScope.launch {
            try {
                val rawParsed = AutofillStructureParser.parse(
                    structure = structure,
                    isManualRequest = isManualRequest
                )
                if (!rawParsed.hasTargetFields) {
                    if (!cancellationSignal.isCanceled) {
                        runCatching { callback.onSuccess(null) }
                    }
                    return@launch
                }

                // Recover webDomain from earlier FillContexts in multi-step browser flows (e.g. amazon.de / ebay.de)
                val effectiveWebDomain = rawParsed.webDomain
                    ?: AutofillStructureParser.resolveSessionWebDomain(fillContexts)
                val parsed = if (effectiveWebDomain != rawParsed.webDomain) {
                    rawParsed.copy(webDomain = effectiveWebDomain)
                } else {
                    rawParsed
                }

                val passwords = database.passwordDao().getActivePasswordsList()
                val trustedAppLinks = vaultPrefs.getTrustedAutofillAppLinks()
                val allMatchesWithTrust = AutofillMatcher.findMatchesWithTrust(
                    entries = passwords,
                    webDomain = parsed.webDomain,
                    packageName = parsed.packageName,
                    trustedAppLinks = trustedAppLinks
                )
                // Phishing Guard (§1.7): only expose 1-tap inline credential chips for VERIFIED
                // matches (trusted browser domains, exact androidapp://<pkg> URLs, or user-linked apps).
                // Unverified heuristic native-app matches stay behind the AIPOS Vault chip so the
                // user explicitly reviews and confirms the exact packageName before filling.
                val verifiedBaseMatches = allMatchesWithTrust
                    .filter { it.trustLevel == MatchTrustLevel.VERIFIED }
                    .map { it.entry }

                // Promote the account authenticated seconds ago on Step 1 to #1 for Step 2 / Step 3
                val keyguardLocked = getSystemService(KeyguardManager::class.java)?.isDeviceLocked == true
                if (keyguardLocked) {
                    AutofillSessionCache.clear()
                }
                val recentEntryId = if (keyguardLocked) null else {
                    AutofillSessionCache.getRecentEntryForContext(
                        webDomain = parsed.webDomain,
                        packageName = parsed.packageName
                    )
                }
                val matches: List<PasswordEntry> = if (recentEntryId != null) {
                    val recentEntry = verifiedBaseMatches.firstOrNull { it.id == recentEntryId }
                        ?: passwords.firstOrNull { candidate ->
                            candidate.id == recentEntryId &&
                                AutofillMatcher.isFillableCredential(candidate) &&
                                AutofillMatcher.classifyMatchTrust(
                                    entry = candidate,
                                    webDomain = parsed.webDomain,
                                    packageName = parsed.packageName,
                                    trustedAppLinks = trustedAppLinks
                                ) == MatchTrustLevel.VERIFIED
                        }
                    if (recentEntry != null) {
                        listOf(recentEntry) + verifiedBaseMatches.filterNot { it.id == recentEntryId }
                    } else {
                        verifiedBaseMatches
                    }
                } else {
                    verifiedBaseMatches
                }

                val responseBuilder = FillResponse.Builder()

                val inlineSpecs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    InlinePresentationHelper.getSupportedSpecs(request.inlineSuggestionsRequest)
                } else emptyList()

                val maxInlineSlots = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    request.inlineSuggestionsRequest?.maxSuggestionCount ?: 0
                } else 0

                val isOtpOnlyScreen = parsed.otpFieldIds.isNotEmpty() && parsed.passwordId == null

                if (isOtpOnlyScreen) {
                    val hasTotpMatches = matches.any {
                        !it.encryptedTotpSecret.isNullOrBlank() && !it.totpIv.isNullOrBlank()
                    }
                    if (!shouldServeOtpResponse(
                            isTentativeSixBoxOtp = parsed.isTentativeSixBoxOtp,
                            hasTotpMatches = hasTotpMatches,
                            isManualRequest = isManualRequest
                        )
                    ) {
                        if (!cancellationSignal.isCanceled) {
                            runCatching { callback.onSuccess(null) }
                        }
                        return@launch
                    }
                    populateOtpDatasets(
                        responseBuilder = responseBuilder,
                        parsed = parsed,
                        matches = matches,
                        inlineSpecs = inlineSpecs,
                        maxInlineSlots = maxInlineSlots
                    )
                } else {
                    val hasCompletedStep1Session = !keyguardLocked &&
                        AutofillSessionCache.hasCompletedStep1Fill(
                            webDomain = parsed.webDomain,
                            packageName = parsed.packageName
                        )
                    populateLoginDatasets(
                        responseBuilder = responseBuilder,
                        parsed = parsed,
                        matches = matches,
                        hasRecentStep1Session = hasCompletedStep1Session,
                        inlineSpecs = inlineSpecs,
                        maxInlineSlots = maxInlineSlots
                    )

                    // Smart SaveInfo gating: only prompt to save on genuinely new accounts or explicit sign-up/change-password flows,
                    // never inside AIPOS itself, never for excluded sites/apps, unknown browser domains, or already-saved OS PIN screens.
                    if (shouldAttachSaveInfo(
                            savePromptEnabled = vaultPrefs.isAutofillSavePromptEnabled(),
                            hasPasswordField = parsed.passwordId != null,
                            hasMatches = matches.isNotEmpty(),
                            isNewPasswordFlow = parsed.isNewPasswordFlow,
                            webDomain = parsed.webDomain,
                            packageName = parsed.packageName,
                            ownPackageName = this@AiposAutofillService.packageName,
                            isOriginExcepted = vaultPrefs.isAutofillSaveExcepted(parsed.webDomain, parsed.packageName)
                        )
                    ) {
                        buildSaveInfo(parsed)?.let { responseBuilder.setSaveInfo(it) }
                    }
                }

                if (!cancellationSignal.isCanceled) {
                    runCatching { callback.onSuccess(responseBuilder.build()) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (!cancellationSignal.isCanceled) {
                    runCatching { callback.onSuccess(null) }
                }
            }
        }

        cancellationSignal.setOnCancelListener {
            fillJob.cancel()
        }
    }

    private fun populateOtpDatasets(
        responseBuilder: FillResponse.Builder,
        parsed: ParsedAutofillStructure,
        matches: List<PasswordEntry>,
        inlineSpecs: List<android.widget.inline.InlinePresentationSpec>,
        maxInlineSlots: Int
    ) {
        val totpMatches = matches.filter {
            !it.encryptedTotpSecret.isNullOrBlank() && !it.totpIv.isNullOrBlank()
        }

        val maxOtpChips = if (inlineSpecs.isNotEmpty() && maxInlineSlots > 0) {
            maxOf(0, minOf(3, maxInlineSlots - 1))
        } else 3

        var inlineSlotIndex = 0
        for ((idx, match) in totpMatches.take(maxOtpChips).withIndex()) {
            val chipTitle = "2FA Code • ${match.title}"
            val chipSubtitle = match.displayIdentifier.ifBlank { "Fill 6-digit TOTP" }

            val menuPresentation = RemoteViews(packageName, R.layout.autofill_dataset_item).apply {
                setTextViewText(R.id.autofill_title, chipTitle)
                setTextViewText(R.id.autofill_subtitle, chipSubtitle)
            }

            val inlinePresentation = if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                inlineSpecs.isNotEmpty() &&
                inlineSlotIndex < maxInlineSlots
            ) {
                val spec = inlineSpecs[minOf(inlineSlotIndex, inlineSpecs.lastIndex)]
                inlineSlotIndex++
                InlinePresentationHelper.createTotpChip(
                    context = this,
                    spec = spec,
                    title = chipTitle,
                    subtitle = chipSubtitle,
                    requestCodeOffset = 600 + idx
                )
            } else null

            val intentSender = AutofillAuthActivity.createIntentSender(
                context = this,
                mode = AutofillAuthActivity.MODE_FILL_OTP,
                entryId = match.id,
                usernameId = null,
                passwordId = null,
                otpFieldIds = parsed.otpFieldIds,
                singleCharOtpBoxIndex = parsed.singleCharOtpBoxIndex ?: 0,
                webDomain = parsed.webDomain,
                targetPackageName = parsed.packageName,
                entryTitle = match.title,
                entryUsername = match.displayIdentifier,
                requestCode = REQUEST_CODE_OTP_BASE + match.id
            )

            responseBuilder.addDataset(
                buildAuthenticatedDataset(
                    targetIds = parsed.otpFieldIds,
                    menuPresentation = menuPresentation,
                    inlinePresentation = inlinePresentation,
                    intentSender = intentSender
                )
            )
        }

        // Trailing AIPOS Vault chip so the user can still pick any 2FA account if domain didn't auto-match
        val vaultMenuPresentation = RemoteViews(packageName, R.layout.autofill_search_item)
        val vaultInlinePresentation = if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            inlineSpecs.isNotEmpty() &&
            inlineSlotIndex < maxInlineSlots
        ) {
            val spec = inlineSpecs[minOf(inlineSlotIndex, inlineSpecs.lastIndex)]
            val hasOtherChips = inlineSlotIndex > 0
            InlinePresentationHelper.createVaultActionChip(
                context = this,
                spec = spec,
                pinned = hasOtherChips && maxInlineSlots >= 2,
                showLabel = !hasOtherChips,
                requestCodeOffset = 905
            )
        } else null

        val pickerIntentSender = AutofillAuthActivity.createIntentSender(
            context = this,
            mode = AutofillAuthActivity.MODE_PICKER,
            entryId = -1,
            usernameId = null,
            passwordId = null,
            otpFieldIds = parsed.otpFieldIds,
            singleCharOtpBoxIndex = parsed.singleCharOtpBoxIndex ?: 0,
            webDomain = parsed.webDomain,
            targetPackageName = parsed.packageName,
            requestCode = REQUEST_CODE_PICKER
        )

        responseBuilder.addDataset(
            buildAuthenticatedDataset(
                targetIds = parsed.otpFieldIds,
                menuPresentation = vaultMenuPresentation,
                inlinePresentation = vaultInlinePresentation,
                intentSender = pickerIntentSender
            )
        )
    }

    private fun populateLoginDatasets(
        responseBuilder: FillResponse.Builder,
        parsed: ParsedAutofillStructure,
        matches: List<PasswordEntry>,
        hasRecentStep1Session: Boolean,
        inlineSpecs: List<android.widget.inline.InlinePresentationSpec>,
        maxInlineSlots: Int
    ) {
        val loginTargetIds = resolveLoginDatasetTargetIds(
            usernameId = parsed.usernameId,
            passwordId = parsed.passwordId,
            confirmPasswordId = parsed.confirmPasswordId,
            focusedId = parsed.focusedId,
            usernameText = parsed.usernameText,
            hasCompletedStep1Session = hasRecentStep1Session
        )

        val isTrustedBrowserMissingDomain =
            parsed.webDomain.isNullOrBlank() &&
                !parsed.packageName.isNullOrBlank() &&
                parsed.packageName in AutofillMatcher.TRUSTED_BROWSER_PACKAGES

        val isSystemPinPackage = !parsed.packageName.isNullOrBlank() &&
            parsed.packageName in SYSTEM_PIN_PACKAGES

        val shouldOfferSuggestPassword =
            parsed.passwordId != null && !isSystemPinPackage && (
                parsed.isNewPasswordFlow ||
                    (matches.isEmpty() && !isTrustedBrowserMissingDomain)
                )

        val reservedSlots = 1 + if (shouldOfferSuggestPassword) 1 else 0
        val maxMatchChips = if (inlineSpecs.isNotEmpty() && maxInlineSlots > 0) {
            maxOf(0, minOf(3, maxInlineSlots - reservedSlots))
        } else {
            3
        }

        var inlineSlotIndex = 0

        fun addSuggestPasswordDataset() {
            val menuPresentation = RemoteViews(packageName, R.layout.autofill_generate_item)
            val inlinePresentation = if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                inlineSpecs.isNotEmpty() &&
                inlineSlotIndex < maxInlineSlots
            ) {
                val spec = inlineSpecs[minOf(inlineSlotIndex, inlineSpecs.lastIndex)]
                inlineSlotIndex++
                InlinePresentationHelper.createSuggestPasswordChip(
                    context = this@AiposAutofillService,
                    spec = spec,
                    requestCodeOffset = 500
                )
            } else null

            val intentSender = AutofillAuthActivity.createIntentSender(
                context = this@AiposAutofillService,
                mode = AutofillAuthActivity.MODE_SUGGEST_PASSWORD,
                entryId = -2,
                usernameId = parsed.usernameId,
                passwordId = parsed.passwordId,
                confirmPasswordId = parsed.confirmPasswordId,
                webDomain = parsed.webDomain,
                targetPackageName = parsed.packageName,
                prefillUsername = parsed.usernameText,
                requestCode = REQUEST_CODE_SUGGEST
            )

            responseBuilder.addDataset(
                buildAuthenticatedDataset(
                    targetIds = loginTargetIds,
                    menuPresentation = menuPresentation,
                    inlinePresentation = inlinePresentation,
                    intentSender = intentSender
                )
            )
        }

        if (shouldOfferSuggestPassword && parsed.isNewPasswordFlow) {
            addSuggestPasswordDataset()
        }

        val isPasswordOnlyScreen = shouldLabelAsPasswordStep(
            hasPasswordId = parsed.passwordId != null,
            hasUsernameId = parsed.usernameId != null,
            isPasswordFocused = parsed.focusedId != null && parsed.focusedId == parsed.passwordId,
            usernameText = parsed.usernameText,
            hasRecentStep1Session = hasRecentStep1Session
        )

        for ((idx, match) in matches.take(maxMatchChips).withIndex()) {
            val resolvedIdentifier = AutofillMatcher.resolveLoginIdentifierForField(
                username = match.username,
                email = match.email,
                prefersEmail = parsed.usernamePrefersEmail
            )
            val (primaryLabel, secondaryLabel) = formatCredentialChipLabels(
                title = match.title,
                username = resolvedIdentifier,
                url = match.url,
                isPasswordOnlyScreen = isPasswordOnlyScreen
            )

            val menuPresentation = RemoteViews(packageName, R.layout.autofill_dataset_item).apply {
                setTextViewText(R.id.autofill_title, primaryLabel)
                setTextViewText(R.id.autofill_subtitle, secondaryLabel)
            }

            val inlinePresentation = if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                inlineSpecs.isNotEmpty() &&
                inlineSlotIndex < maxInlineSlots
            ) {
                val spec = inlineSpecs[minOf(inlineSlotIndex, inlineSpecs.lastIndex)]
                inlineSlotIndex++
                InlinePresentationHelper.createCredentialChip(
                    context = this@AiposAutofillService,
                    spec = spec,
                    title = primaryLabel,
                    subtitle = secondaryLabel,
                    requestCodeOffset = idx + 1
                )
            } else null

            val entryUsernameId = resolveEntryUsernameTargetId(
                usernameId = parsed.usernameId,
                passwordId = parsed.passwordId,
                focusedId = parsed.focusedId,
                usernameText = parsed.usernameText,
                entryUsername = resolvedIdentifier,
                entryEmail = match.email,
                hasCompletedStep1Session = hasRecentStep1Session
            )

            val intentSender = AutofillAuthActivity.createIntentSender(
                context = this@AiposAutofillService,
                mode = AutofillAuthActivity.MODE_FILL_ENTRY,
                entryId = match.id,
                usernameId = entryUsernameId,
                passwordId = parsed.passwordId,
                confirmPasswordId = parsed.confirmPasswordId,
                webDomain = parsed.webDomain,
                targetPackageName = parsed.packageName,
                prefillUsername = parsed.usernameText,
                prefersEmail = parsed.usernamePrefersEmail,
                entryTitle = match.title,
                entryUsername = resolvedIdentifier,
                requestCode = match.id
            )

            responseBuilder.addDataset(
                buildAuthenticatedDataset(
                    targetIds = loginTargetIds,
                    menuPresentation = menuPresentation,
                    inlinePresentation = inlinePresentation,
                    intentSender = intentSender
                )
            )
        }

        if (shouldOfferSuggestPassword && !parsed.isNewPasswordFlow) {
            addSuggestPasswordDataset()
        }

        val vaultMenuPresentation = RemoteViews(packageName, R.layout.autofill_search_item)
        val vaultInlinePresentation = if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            inlineSpecs.isNotEmpty() &&
            inlineSlotIndex < maxInlineSlots
        ) {
            val spec = inlineSpecs[minOf(inlineSlotIndex, inlineSpecs.lastIndex)]
            val hasOtherChips = inlineSlotIndex > 0
            InlinePresentationHelper.createVaultActionChip(
                context = this@AiposAutofillService,
                spec = spec,
                pinned = hasOtherChips && maxInlineSlots >= 2,
                showLabel = !hasOtherChips,
                requestCodeOffset = 900
            )
        } else null

        val searchIntentSender = AutofillAuthActivity.createIntentSender(
            context = this@AiposAutofillService,
            mode = AutofillAuthActivity.MODE_PICKER,
            entryId = -1,
            usernameId = parsed.usernameId,
            passwordId = parsed.passwordId,
            confirmPasswordId = parsed.confirmPasswordId,
            webDomain = parsed.webDomain,
            targetPackageName = parsed.packageName,
            prefillUsername = parsed.usernameText,
            prefersEmail = parsed.usernamePrefersEmail,
            requestCode = REQUEST_CODE_PICKER
        )

        responseBuilder.addDataset(
            buildAuthenticatedDataset(
                targetIds = loginTargetIds,
                menuPresentation = vaultMenuPresentation,
                inlinePresentation = vaultInlinePresentation,
                intentSender = searchIntentSender
            )
        )
    }

    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) {
        if (!vaultPrefs.isAutofillSavePromptEnabled()) {
            callback.onSuccess()
            return
        }

        serviceScope.launch {
            try {
                val saveContext = AutofillStructureParser.parseSaveContext(request.fillContexts)
                if (saveContext == null || saveContext.password.isBlank()) {
                    callback.onSuccess()
                    return@launch
                }

                // Never save credentials from AIPOS's own screens or user-excluded sites/apps (#21)
                if (saveContext.packageName == this@AiposAutofillService.packageName ||
                    vaultPrefs.isAutofillSaveExcepted(saveContext.webDomain, saveContext.packageName)
                ) {
                    runCatching { callback.onSuccess() }
                    return@launch
                }

                val activePasswords = database.passwordDao().getActivePasswordsList()
                val matches = AutofillMatcher.findMatches(
                    entries = activePasswords,
                    webDomain = saveContext.webDomain,
                    packageName = saveContext.packageName
                )

                val matchingUserEntry = if (saveContext.username.isNotBlank()) {
                    matches.firstOrNull {
                        it.username.equals(saveContext.username, ignoreCase = true) ||
                            it.email.equals(saveContext.username, ignoreCase = true)
                    }
                } else {
                    matches.firstOrNull { it.username.isBlank() && it.email.isBlank() } ?: matches.firstOrNull()
                }

                // Check all matched entries (including password-only / PIN entries with blank username)
                // so already-saved PINs or passwords never trigger redundant Save prompts.
                val entriesToCompare = if (saveContext.username.isNotBlank()) {
                    val byUser = matches.filter {
                        it.username.equals(saveContext.username, ignoreCase = true) ||
                            it.email.equals(saveContext.username, ignoreCase = true)
                    }
                    byUser.ifEmpty { matches.filter { it.username.isBlank() && it.email.isBlank() } }
                } else {
                    matches
                }
                val alreadySavedIdenticalPassword = entriesToCompare.any { entry ->
                    val existingDecrypted = try {
                        if (entry.encryptedPassword.isNotBlank() && entry.iv.isNotBlank()) {
                            cryptoManager.decrypt(entry.encryptedPassword, entry.iv)
                        } else null
                    } catch (_: Exception) {
                        null
                    }
                    existingDecrypted == saveContext.password
                }
                if (alreadySavedIdenticalPassword) {
                    runCatching { callback.onSuccess() }
                    return@launch
                }

                val token = PendingAutofillSaveStore.put(
                    PendingSavePayload(
                        username = saveContext.username,
                        password = saveContext.password,
                        webDomain = saveContext.webDomain,
                        packageName = saveContext.packageName,
                        existingEntryId = matchingUserEntry?.id,
                        existingTitle = matchingUserEntry?.title
                    )
                )

                val saveIntent = Intent(this@AiposAutofillService, AutofillSaveActivity::class.java).apply {
                    putExtra(AutofillSaveActivity.EXTRA_SAVE_TOKEN, token)
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val pendingIntent = PendingIntent.getActivity(
                        this@AiposAutofillService,
                        REQUEST_CODE_SAVE,
                        saveIntent,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                    runCatching { callback.onSuccess(pendingIntent.intentSender) }
                } else {
                    saveIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(saveIntent)
                    runCatching { callback.onSuccess() }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                runCatching { callback.onSuccess() }
            }
        }
    }

    override fun onDestroy() {
        // Do NOT clear AutofillSessionCache here: Android's AutofillManagerService unbinds
        // AutofillService after ~5s of binder idle between Step 1 and Step 2 of multi-step logins
        // (e.g., amazon.de /ap/signin -> /ax/claim). Cache expiration is enforced by its 45s
        // monotonic TTL, process-wide ACTION_SCREEN_OFF observer, keyguard lock checks, and vault lock.
        super.onDestroy()
        serviceScope.cancel()
    }

    @Suppress("DEPRECATION")
    private fun buildAuthenticatedDataset(
        targetIds: List<AutofillId>,
        menuPresentation: RemoteViews,
        inlinePresentation: InlinePresentation?,
        intentSender: android.content.IntentSender
    ): Dataset {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val presentationsBuilder = Presentations.Builder()
                .setMenuPresentation(menuPresentation)
            if (inlinePresentation != null) {
                presentationsBuilder.setInlinePresentation(inlinePresentation)
            }
            val builder = Dataset.Builder(presentationsBuilder.build())
                .setAuthentication(intentSender)
            val emptyField = Field.Builder().build()
            for (id in targetIds) {
                builder.setField(id, emptyField)
            }
            return builder.build()
        }

        val builder = Dataset.Builder(menuPresentation)
            .setAuthentication(intentSender)
        for (id in targetIds) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && inlinePresentation != null) {
                builder.setValue(id, null, menuPresentation, inlinePresentation)
            } else {
                builder.setValue(id, null, menuPresentation)
            }
        }
        return builder.build()
    }

    private fun buildSaveInfo(parsed: ParsedAutofillStructure): SaveInfo? {
        val passwordId = parsed.passwordId ?: return null
        val saveType = if (parsed.usernameId != null) {
            SaveInfo.SAVE_DATA_TYPE_USERNAME or SaveInfo.SAVE_DATA_TYPE_PASSWORD
        } else {
            SaveInfo.SAVE_DATA_TYPE_PASSWORD
        }

        val builder = SaveInfo.Builder(saveType, arrayOf(passwordId))
        val optionalIds = buildList {
            parsed.usernameId?.let { add(it) }
            parsed.confirmPasswordId?.let { add(it) }
        }
        if (optionalIds.isNotEmpty()) {
            builder.setOptionalIds(optionalIds.toTypedArray())
        }

        if (!parsed.webDomain.isNullOrBlank()) {
            builder.setFlags(SaveInfo.FLAG_SAVE_ON_ALL_VIEWS_INVISIBLE)
        }
        return builder.build()
    }

    companion object {
        private const val REQUEST_CODE_PICKER = -1001
        private const val REQUEST_CODE_SUGGEST = -1002
        private const val REQUEST_CODE_SAVE = -1003
        private const val REQUEST_CODE_OTP_BASE = 200000

        private val SYSTEM_PIN_PACKAGES = setOf(
            "com.android.settings",
            "com.android.systemui",
            "com.android.permissioncontroller"
        )

        /**
         * Gates tentative bare 6-box `<input type="text">` OTP detections (used when GeckoView
         * strips `autocomplete="one-time-code"` / `maxlength="1"` / `inputmode="numeric"` on sites
         * like posteo.de) so they ONLY trigger when the matched site has a TOTP-configured entry
         * in AIPOS or the user explicitly triggered a manual Autofill request.
         */
        internal fun shouldServeOtpResponse(
            isTentativeSixBoxOtp: Boolean,
            hasTotpMatches: Boolean,
            isManualRequest: Boolean
        ): Boolean {
            if (!isTentativeSixBoxOtp) return true
            return hasTotpMatches || isManualRequest
        }

        /**
         * Determines whether SaveInfo should be attached to a FillResponse.
         * Suppresses save prompts inside AIPOS itself, for user-excluded sites/apps,
         * on already-saved credentials, unknown browser contexts (missing webDomain),
         * and OS settings PIN verification/confirm screens once saved (while still
         * allowing explicit new/change PIN screens like ChooseLockPassword so onSaveRequest
         * can compare the submitted PIN and prompt "Update PIN in AIPOS?" if it changed).
         */
        internal fun shouldAttachSaveInfo(
            savePromptEnabled: Boolean,
            hasPasswordField: Boolean,
            hasMatches: Boolean,
            isNewPasswordFlow: Boolean,
            webDomain: String?,
            packageName: String?,
            ownPackageName: String? = null,
            isOriginExcepted: Boolean = false
        ): Boolean {
            if (!savePromptEnabled || !hasPasswordField || isOriginExcepted) return false
            if (!ownPackageName.isNullOrBlank() && packageName == ownPackageName) return false
            val isTrustedBrowserMissingDomain =
                webDomain.isNullOrBlank() &&
                    !packageName.isNullOrBlank() &&
                    packageName in AutofillMatcher.TRUSTED_BROWSER_PACKAGES
            if (isTrustedBrowserMissingDomain) return false

            if (hasMatches && !isNewPasswordFlow && !packageName.isNullOrBlank() && packageName in SYSTEM_PIN_PACKAGES) {
                return false
            }

            return !hasMatches || isNewPasswordFlow
        }

        /**
         * Resolves which AutofillIds a login Dataset should target.
         * On 2-step SPAs (e.g., buymeacoffee.com/login Step 2 where #user_email stays in the DOM
         * already populated while #password is dynamically mounted and focused), omitting the
         * already-populated usernameId prevents Partition-1 AutofillId collisions in Chromium and
         * avoids triggering React onChange handlers on #user_email that could reset Step 2 (#21).
         */
        internal fun <T : Any> resolveLoginDatasetTargetIds(
            usernameId: T?,
            passwordId: T?,
            confirmPasswordId: T?,
            focusedId: T?,
            usernameText: String?,
            hasCompletedStep1Session: Boolean
        ): List<T> {
            val isStep2PasswordFocusWithPopulatedUsername =
                passwordId != null &&
                    focusedId != null &&
                    focusedId == passwordId &&
                    (!usernameText.isNullOrBlank() || hasCompletedStep1Session)
            return buildList {
                if (!isStep2PasswordFocusWithPopulatedUsername) {
                    usernameId?.let { add(it) }
                }
                passwordId?.let { add(it) }
                confirmPasswordId?.let { add(it) }
            }
        }

        /**
         * Resolves whether an individual [AutofillAuthActivity.MODE_FILL_ENTRY] chip should also
         * overwrite [usernameId]. On Step 2 password focus, skips re-injecting [usernameId] when
         * Step 1 already completed or the existing [usernameText] already matches [entryUsername]
         * (avoiding React onChange resets), while still updating [usernameId] if a multi-account
         * user explicitly chooses a different account on a pre-filled 1-page login form.
         */
        internal fun <T : Any> resolveEntryUsernameTargetId(
            usernameId: T?,
            passwordId: T?,
            focusedId: T?,
            usernameText: String?,
            entryUsername: String,
            hasCompletedStep1Session: Boolean,
            entryEmail: String = ""
        ): T? {
            if (usernameId == null) return null
            val isPasswordFocused = passwordId != null && focusedId != null && focusedId == passwordId
            if (!isPasswordFocused) return usernameId
            if (hasCompletedStep1Session) return null
            val trimmedInput = usernameText?.trim().orEmpty()
            val alreadyMatchesEntry = trimmedInput.isNotEmpty() && (
                trimmedInput.equals(entryUsername.trim(), ignoreCase = true) ||
                    (entryEmail.isNotBlank() && trimmedInput.equals(entryEmail.trim(), ignoreCase = true))
                )
            return if (alreadyMatchesEntry) null else usernameId
        }

        /**
         * Determines whether the inline credential chip should display "Password • <Site>"
         * (true on Step-2 password-only pages, whenever the user actively focused the password
         * box, or when continuing within the 45-second Step-1 -> Step-2 grace window).
         */
        internal fun shouldLabelAsPasswordStep(
            hasPasswordId: Boolean,
            hasUsernameId: Boolean,
            isPasswordFocused: Boolean,
            usernameText: String? = null,
            hasRecentStep1Session: Boolean = false
        ): Boolean {
            if (!hasPasswordId) return false
            return !hasUsernameId || isPasswordFocused || hasRecentStep1Session
        }

        /**
         * Formats the inline keyboard chip title & subtitle. On Step 2 password-only pages
         * (e.g., amazon.de after entering email), clearly labels the chip as a Password fill
         * so users know 1 tap fills their saved password instead of re-entering their email.
         */
        internal fun formatCredentialChipLabels(
            title: String,
            username: String,
            url: String,
            isPasswordOnlyScreen: Boolean
        ): Pair<String, String> {
            if (isPasswordOnlyScreen) {
                val primary = "Password • ${title.ifBlank { "AIPOS" }}"
                val secondary = username.ifBlank {
                    AutofillMatcher.extractCleanDomain(url).ifBlank { "Fill saved password" }
                }
                return primary to secondary
            }
            val primary = username.ifBlank { title }
            val secondary = if (username.isNotBlank()) {
                title
            } else {
                AutofillMatcher.extractCleanDomain(url).ifBlank { "AIPOS Vault" }
            }
            return primary to secondary
        }
    }
}
