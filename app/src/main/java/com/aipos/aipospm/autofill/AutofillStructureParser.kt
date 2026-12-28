package com.aipos.aipospm.autofill

import android.app.assist.AssistStructure
import android.os.Build
import android.service.autofill.FillContext
import android.text.InputType
import android.view.View
import android.view.autofill.AutofillId
import androidx.annotation.RequiresApi
import java.util.Locale

/**
 * Result data class containing target AutofillIds (login + 2FA OTP), current text values,
 * sign-up heuristics, and context identifiers parsed from an Android AssistStructure.
 */
data class ParsedAutofillStructure(
    val usernameId: AutofillId?,
    val passwordId: AutofillId?,
    val confirmPasswordId: AutofillId? = null,
    val otpFieldIds: List<AutofillId> = emptyList(),
    val isTentativeSixBoxOtp: Boolean = false,
    val singleCharOtpBoxIndex: Int? = null,
    val webDomain: String?,
    val packageName: String?,
    val isNewPasswordFlow: Boolean = false,
    val focusedId: AutofillId? = null,
    val usernameText: String? = null,
    val passwordText: String? = null,
    val usernamePrefersEmail: Boolean = false
) {
    val hasTargetFields: Boolean
        get() = usernameId != null || passwordId != null || otpFieldIds.isNotEmpty()
}

/**
 * Aggregated credentials and origin context extracted across one or more
 * FillContexts (supports both single-screen and two-step login flows).
 */
data class ParsedSaveContext(
    val username: String,
    val password: String,
    val webDomain: String?,
    val packageName: String?
)

/**
 * Heuristic parser for Android AssistStructure hierarchies.
 * Detects username, email, password, confirm-password, single OTP, and split multi-box OTP
 * fields across native apps and WebViews/GeckoView browsers.
 */
@RequiresApi(Build.VERSION_CODES.O)
object AutofillStructureParser {

    private val NON_TEXT_HTML_INPUT_TYPES = setOf(
        "hidden", "checkbox", "radio", "submit", "button", "reset",
        "image", "file", "range", "color", "date", "datetime-local",
        "month", "week", "time"
    )

    private val HIDDEN_CSS_CLASS_TOKENS = setOf(
        "aok-hidden", "a-hidden", "d-none", "hidden",
        "sr-only", "visually-hidden", "u-hidden", "is-hidden",
        "opacity-0", "invisible", "max-h-0", "h-0", "w-0",
        "scale-0", "scale-y-0", "pointer-events-none"
    )

    private val OVERFLOW_CLIP_CSS_CLASS_TOKENS = setOf(
        "overflow-hidden", "overflow-y-hidden", "overflow-x-hidden", "overflow-clip"
    )

    private val NON_INPUT_VIEW_SIMPLE_NAMES = setOf(
        "checkbox", "appcompatcheckbox", "materialcheckbox",
        "radiobutton", "appcompatradiobutton", "materialradiobutton",
        "switch", "switchcompat", "materialswitch", "togglebutton", "compoundbutton",
        "button", "appcompatbutton", "materialbutton", "imagebutton", "appcompatimagebutton",
        "imageview", "appcompatimageview", "seekbar", "progressbar", "spinner",
        "textview", "appcompattextview", "materialtextview"
    )

    internal data class OtpCandidateDescriptor(
        val isFocused: Boolean,
        val isVisible: Boolean,
        val isPassword: Boolean,
        val isUsername: Boolean,
        val isOtp: Boolean,
        val isSingleCharOtpBox: Boolean,
        val isNumericOrTel: Boolean,
        val isEditableText: Boolean,
        val isNonLogin: Boolean,
        val isLockedOtpSibling: Boolean = false,
        val currentTextLength: Int = 0
    )

    private data class CandidateNode(
        val autofillId: AutofillId,
        val isFocused: Boolean,
        val isVisible: Boolean,
        val hasNonZeroBounds: Boolean,
        val width: Int = 0,
        val height: Int = 0,
        val hasCollapsedClippingAncestor: Boolean = false,
        val isPassword: Boolean,
        val isNewPassword: Boolean,
        val isConfirmPassword: Boolean,
        val isUsername: Boolean,
        val isEmailSpecific: Boolean = false,
        val isOtp: Boolean,
        val isSingleCharOtpBox: Boolean,
        val singleCharOtpBoxIndex: Int? = null,
        val isNumericOrTel: Boolean,
        val isEditableText: Boolean,
        val isNonLogin: Boolean,
        val isLockedOtpSibling: Boolean = false,
        val currentText: String?
    )

    fun parse(structure: AssistStructure, isManualRequest: Boolean = false): ParsedAutofillStructure {
        var foundWebDomain: String? = null
        var hasOtpPageContext = false
        var hasNewPasswordPageContext = false
        val packageName = structure.activityComponent?.packageName
        val activityClassName = structure.activityComponent?.className
        val allowWebDomain = packageName != null && packageName in AutofillMatcher.TRUSTED_BROWSER_PACKAGES
        val rawCandidates = mutableListOf<CandidateNode>()

        for (i in 0 until structure.windowNodeCount) {
            val windowNode = structure.getWindowNodeAt(i)
            val root = windowNode.rootViewNode ?: continue

            traverseNode(root) { node, isEffectivelyVisible, hasCollapsedClippingAncestor ->
                if (allowWebDomain && foundWebDomain.isNullOrBlank() && !node.webDomain.isNullOrBlank()) {
                    val scheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        node.webScheme?.lowercase(Locale.ROOT)
                    } else null
                    // Accept null or blank webScheme (GeckoView / WebLibre can report "" on partial updates)
                    if (scheme.isNullOrBlank() || scheme == "https" || scheme == "http") {
                        foundWebDomain = node.webDomain
                    }
                }

                if (isEffectivelyVisible && (!hasOtpPageContext || !hasNewPasswordPageContext)) {
                    val textSnippet = node.text?.toString()?.takeIf { it.isNotBlank() }?.take(256)
                        ?: node.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.take(256)
                    if (textSnippet != null) {
                        if (!hasOtpPageContext && isOtpPageContextText(textSnippet)) {
                            hasOtpPageContext = true
                        }
                        if (!hasNewPasswordPageContext && isNewPasswordPageContextText(textSnippet)) {
                            hasNewPasswordPageContext = true
                        }
                    }
                }

                val autofillId = node.autofillId ?: return@traverseNode
                // Strictly ignore non-fillable elements (checkboxes like "Passwort einblenden",
                // hidden inputs like <input type="hidden" name="email">, labels, links, buttons).
                // Allow readonly/disabled text/numeric HTML <input> nodes ONLY as locked split-OTP
                // sibling candidates (never eligible as username/password login fields).
                if (!isFillableTextNode(node)) {
                    if (isLockedOtpSiblingNode(node)) {
                        val lockedText = extractNodeText(node)
                        rawCandidates.add(
                            CandidateNode(
                                autofillId = autofillId,
                                isFocused = node.isFocused,
                                isVisible = isEffectivelyVisible || node.isFocused,
                                hasNonZeroBounds = node.width > 0 && node.height > 0,
                                width = node.width,
                                height = node.height,
                                hasCollapsedClippingAncestor = hasCollapsedClippingAncestor,
                                isPassword = false,
                                isNewPassword = false,
                                isConfirmPassword = false,
                                isUsername = false,
                                isOtp = false,
                                isSingleCharOtpBox = isSingleCharOtpHtmlInput(extractHtmlAttributes(node)),
                                isNumericOrTel = isNumericOrTelHtmlInput(extractHtmlAttributes(node)),
                                isEditableText = false,
                                isNonLogin = false,
                                isLockedOtpSibling = true,
                                currentText = lockedText
                            )
                        )
                    }
                    return@traverseNode
                }

                // Evaluate OTP BEFORE password so German "Einmal-Passwort" / "One-time password"
                // is never misclassified as a login password field.
                val isOtp = isOtpField(node)
                val isPwd = if (isOtp) false else isPasswordField(node)
                val isNewPwd = if (isPwd) isNewPasswordField(node) else false
                val isConfirmPwd = if (isPwd) isConfirmPasswordField(node) else false
                val isSingleCharBox = if (isPwd) false else isSingleCharOtpBox(node)
                val singleCharBoxIndex = if (isSingleCharBox) extractSingleCharOtpBoxIndex(node) else null
                val isNumericOrTel = if (isPwd) false else isNumericOrTelInput(node)
                val isUser = if (isPwd || isOtp || isSingleCharBox) false else isUsernameField(node)
                val isEmailSpecific = if (isUser) isEmailSpecificField(node) else false
                val isEditable = isEditableTextField(node)
                val isNonLogin = if (isPwd || isOtp || isUser) false else isNonLoginInput(
                    inputType = node.inputType,
                    idEntry = node.idEntry,
                    hintText = node.hint?.toString()
                )

                if (isPwd || isUser || isOtp || isSingleCharBox || isEditable) {
                    rawCandidates.add(
                        CandidateNode(
                            autofillId = autofillId,
                            isFocused = node.isFocused,
                            // A currently focused node is always interactive even if a buggy ancestor sets aria-hidden
                            isVisible = isEffectivelyVisible || node.isFocused,
                            hasNonZeroBounds = node.width > 0 && node.height > 0,
                            width = node.width,
                            height = node.height,
                            hasCollapsedClippingAncestor = hasCollapsedClippingAncestor,
                            isPassword = isPwd,
                            isNewPassword = isNewPwd,
                            isConfirmPassword = isConfirmPwd,
                            isUsername = isUser,
                            isEmailSpecific = isEmailSpecific,
                            isOtp = isOtp,
                            isSingleCharOtpBox = isSingleCharBox,
                            singleCharOtpBoxIndex = singleCharBoxIndex,
                            isNumericOrTel = isNumericOrTel,
                            isEditableText = isEditable,
                            isNonLogin = isNonLogin,
                            currentText = extractNodeText(node)
                        )
                    )
                }
            }
        }

        // If the browser populates real layout bounds (focused input has width/height > 0),
        // treat zero-sized non-focused inputs, inputs inside zero-height overflow-clipping
        // wrappers, and GeckoView's full-viewport defaultDimensions fallback for display:none
        // password inputs (e.g. buymeacoffee.com/login Step 1 in WebLibre) as invisible (#21).
        val focusedRaw = rawCandidates.firstOrNull { it.isFocused }
        val candidates = if (focusedRaw?.hasNonZeroBounds == true) {
            rawCandidates.map { c ->
                val isHiddenByZeroOrClip = !c.isFocused && (!c.hasNonZeroBounds || c.hasCollapsedClippingAncestor)
                val isHiddenByGeckoDefaultBounds = isOversizedDefaultBoundsPlaceholder(
                    isBrowserContext = allowWebDomain,
                    isFocused = c.isFocused,
                    isPassword = c.isPassword,
                    nodeWidth = c.width,
                    nodeHeight = c.height,
                    focusedWidth = focusedRaw.width,
                    focusedHeight = focusedRaw.height
                )
                if (isHiddenByZeroOrClip || isHiddenByGeckoDefaultBounds) {
                    c.copy(isVisible = false)
                } else {
                    c
                }
            }
        } else {
            rawCandidates
        }

        val focusedCandidate = candidates.firstOrNull { it.isFocused }
        val passwordCandidates = candidates.filter { it.isPassword }
        val visiblePasswordCandidates = passwordCandidates.filter { it.isVisible }

        // Detect OTP / 2FA fields (single OTP input or split 4..8 digit boxes like eBay / Posteo)
        val otpDescriptors = candidates.map {
            OtpCandidateDescriptor(
                isFocused = it.isFocused,
                isVisible = it.isVisible,
                isPassword = it.isPassword,
                isUsername = it.isUsername,
                isOtp = it.isOtp,
                isSingleCharOtpBox = it.isSingleCharOtpBox,
                isNumericOrTel = it.isNumericOrTel,
                isEditableText = it.isEditableText,
                isNonLogin = it.isNonLogin,
                isLockedOtpSibling = it.isLockedOtpSibling,
                currentTextLength = it.currentText?.length ?: 0
            )
        }
        val otpIndices = resolveOtpFieldIndices(
            candidates = otpDescriptors,
            hasOtpPageContext = hasOtpPageContext,
            hasVisiblePasswords = visiblePasswordCandidates.isNotEmpty()
        )
        val otpFieldIds: List<AutofillId> = otpIndices.map { candidates[it].autofillId }

        // If this screen is an OTP verification step (no visible password fields, or user explicitly
        // focused one of the OTP boxes), do not confuse OTP boxes with username/password login fields.
        val focusedIsOtp = focusedCandidate != null && focusedCandidate.autofillId in otpFieldIds
        if (otpFieldIds.isNotEmpty() && (visiblePasswordCandidates.isEmpty() || focusedIsOtp)) {
            val singleBoxIndex = if (otpIndices.size == 1) {
                val singleCandidate = candidates[otpIndices[0]]
                if (singleCandidate.isSingleCharOtpBox) {
                    singleCandidate.singleCharOtpBoxIndex ?: 1
                } else {
                    null
                }
            } else {
                null
            }
            return ParsedAutofillStructure(
                usernameId = null,
                passwordId = null,
                confirmPasswordId = null,
                otpFieldIds = otpFieldIds,
                isTentativeSixBoxOtp = false,
                singleCharOtpBoxIndex = singleBoxIndex,
                webDomain = foundWebDomain,
                packageName = packageName,
                isNewPasswordFlow = false,
                focusedId = focusedCandidate?.autofillId,
                usernameText = null,
                passwordText = null
            )
        }

        // Fallback for GeckoView/WebLibre split 6-box type="text" TOTP pages (e.g. posteo.de)
        // when the browser strips htmlInfo attributes (autocomplete/maxlength/inputmode) and headings.
        // Gated downstream in AiposAutofillService so it ONLY fires when the matched site has TOTP.
        if (otpFieldIds.isEmpty() && visiblePasswordCandidates.isEmpty()) {
            val bareSixBoxIndices = resolveBareSixBoxOtpIndices(
                candidates = otpDescriptors,
                hasVisiblePasswords = false
            )
            if (bareSixBoxIndices.size == 6) {
                return ParsedAutofillStructure(
                    usernameId = null,
                    passwordId = null,
                    confirmPasswordId = null,
                    otpFieldIds = bareSixBoxIndices.map { candidates[it].autofillId },
                    isTentativeSixBoxOtp = true,
                    webDomain = foundWebDomain,
                    packageName = packageName,
                    isNewPasswordFlow = false,
                    focusedId = focusedCandidate?.autofillId,
                    usernameText = null,
                    passwordText = null
                )
            }
        }

        var targetUsername: CandidateNode? = null
        var targetPassword: CandidateNode? = null
        var confirmPassword: CandidateNode? = null

        if (focusedCandidate != null) {
            if (focusedCandidate.isPassword) {
                targetPassword = focusedCandidate
                val idx = candidates.indexOf(focusedCandidate)
                targetUsername = candidates.take(idx).lastOrNull { it.isUsername && it.isVisible }
                    ?: candidates.take(idx).lastOrNull { it.isEditableText && it.isVisible && !it.isPassword && !it.isOtp && !it.isNonLogin }

                val adjacentFollowingPwd = candidates.drop(idx + 1).take(3)
                    .firstOrNull { it.isPassword && it.isVisible }
                confirmPassword = adjacentFollowingPwd
                    ?: if (focusedCandidate.isConfirmPassword) {
                        candidates.take(idx).lastOrNull { it.isPassword && it.isVisible }
                    } else null
            } else if (shouldTreatFocusedFieldAsUsername(
                    isUsername = focusedCandidate.isUsername,
                    isEditableText = focusedCandidate.isEditableText,
                    hasPasswordOnScreen = passwordCandidates.any { it.isVisible },
                    isManualRequest = isManualRequest
                )
            ) {
                targetUsername = focusedCandidate
                val idx = candidates.indexOf(focusedCandidate)
                val followingVisiblePasswords = candidates.drop(idx + 1).filter { it.isPassword && it.isVisible }
                val visiblePasswords = passwordCandidates.filter { it.isVisible }
                targetPassword = followingVisiblePasswords.firstOrNull() ?: visiblePasswords.firstOrNull()
                if (followingVisiblePasswords.size >= 2) {
                    confirmPassword = followingVisiblePasswords[1]
                } else if (visiblePasswords.size >= 2 && targetPassword?.isNewPassword == true) {
                    confirmPassword = visiblePasswords.firstOrNull { it.autofillId != targetPassword?.autofillId }
                }
            }
        } else {
            val visiblePasswords = passwordCandidates.filter { it.isVisible }.ifEmpty { passwordCandidates }
            targetPassword = visiblePasswords.firstOrNull()
            if (visiblePasswords.size >= 2) {
                if (visiblePasswords.size >= 3) {
                    targetPassword = visiblePasswords[1]
                    confirmPassword = visiblePasswords[2]
                } else {
                    confirmPassword = visiblePasswords[1]
                }
            }
            targetUsername = candidates.firstOrNull { it.isUsername && it.isVisible }
                ?: candidates.firstOrNull { it.isUsername }

            if (targetPassword != null && targetUsername == null) {
                val pwdIdx = candidates.indexOf(targetPassword)
                if (pwdIdx > 0) {
                    targetUsername = candidates.take(pwdIdx).lastOrNull {
                        it.isEditableText && it.isVisible && !it.isPassword && !it.isOtp && !it.isNonLogin
                    }
                }
            }
        }

        // Scope isNewPasswordFlow strictly to the active target form (ignores hidden sign-up/reset modals elsewhere in DOM)
        val isNewPasswordScreen = targetPassword != null && isNewPasswordScreenContext(
            activityClassName = activityClassName,
            hasNewPasswordPageContext = hasNewPasswordPageContext
        )
        val isNewPasswordFlow = computeIsNewPasswordFlow(
            targetIsNewPassword = targetPassword?.isNewPassword == true,
            targetIsConfirmPassword = targetPassword?.isConfirmPassword == true,
            hasConfirmPassword = confirmPassword != null,
            isNewPasswordScreen = isNewPasswordScreen
        )

        return ParsedAutofillStructure(
            usernameId = targetUsername?.autofillId,
            passwordId = targetPassword?.autofillId,
            confirmPasswordId = confirmPassword?.autofillId?.takeIf { it != targetPassword?.autofillId },
            otpFieldIds = otpFieldIds,
            webDomain = foundWebDomain,
            packageName = packageName,
            isNewPasswordFlow = isNewPasswordFlow,
            focusedId = focusedCandidate?.autofillId,
            usernameText = targetUsername?.currentText?.trim()?.takeIf { it.isNotEmpty() },
            passwordText = targetPassword?.currentText?.takeIf { it.isNotEmpty() },
            usernamePrefersEmail = targetUsername?.isEmailSpecific == true
        )
    }

    /**
     * Walks session FillContexts (newest to oldest) to recover a verified webDomain when
     * step 2 or step 3 of a browser flow omits the outer document node's webDomain.
     * Strictly requires the current and source contexts to belong to the exact same trusted browser package.
     */
    fun resolveSessionWebDomain(fillContexts: List<FillContext>): String? {
        val currentPackage = fillContexts.lastOrNull()?.structure?.activityComponent?.packageName
            ?: return null
        if (currentPackage !in AutofillMatcher.TRUSTED_BROWSER_PACKAGES) return null

        for (ctx in fillContexts.asReversed()) {
            val ctxPackage = ctx.structure.activityComponent?.packageName
            if (ctxPackage != currentPackage) continue
            val domain = parse(ctx.structure).webDomain
            if (!domain.isNullOrBlank()) return domain
        }
        return null
    }

    /**
     * Merges one or more FillContexts (newest to oldest) to extract the submitted
     * username, password, webDomain, and packageName during an onSaveRequest.
     */
    fun parseSaveContext(fillContexts: List<FillContext>): ParsedSaveContext? {
        if (fillContexts.isEmpty()) return null
        val parsedSteps = fillContexts.asReversed().map { parse(it.structure) }
        return mergeSaveSteps(parsedSteps)
    }

    internal fun mergeSaveSteps(newestFirstSteps: List<ParsedAutofillStructure>): ParsedSaveContext? {
        if (newestFirstSteps.isEmpty()) return null

        val password = newestFirstSteps.firstNotNullOfOrNull { it.passwordText?.takeIf { p -> p.isNotEmpty() } }
            ?: return null
        val username = newestFirstSteps.firstNotNullOfOrNull { it.usernameText?.trim()?.takeIf { u -> u.isNotEmpty() } }
            .orEmpty()
        val webDomain = newestFirstSteps.firstNotNullOfOrNull { it.webDomain?.takeIf { d -> d.isNotBlank() } }
        val packageName = newestFirstSteps.firstNotNullOfOrNull { it.packageName?.takeIf { p -> p.isNotBlank() } }

        return ParsedSaveContext(
            username = username,
            password = password,
            webDomain = webDomain,
            packageName = packageName
        )
    }

    /**
     * Resolves target OTP field indices from parsed candidates, supporting:
     * 1. Contiguous 4..8 single-char OTP boxes (including an adjacent leading/trailing explicit OTP anchor box)
     * 2. Contiguous 4..8 explicit OTP fields
     * 3. Anchored OTP expansion (1 explicit OTP box + 3..7 adjacent numeric/tel/single-char sibling boxes, e.g. Posteo.de)
     * 4. Page-context-confirmed contiguous 4..8 numeric boxes (or 6-box split inputs) on 2FA screens without box hints
     * 5. Single explicit OTP field fallback
     */
    internal fun resolveOtpFieldIndices(
        candidates: List<OtpCandidateDescriptor>,
        hasOtpPageContext: Boolean,
        hasVisiblePasswords: Boolean
    ): List<Int> {
        val visibleIndexed = candidates.withIndex().filter { it.value.isVisible }
        if (visibleIndexed.isEmpty()) return emptyList()

        val focusedEntry = visibleIndexed.firstOrNull { it.value.isFocused }

        fun pickBestRun(runs: List<List<IndexedValue<OtpCandidateDescriptor>>>): List<Int> {
            val focusedRun = runs.firstOrNull { run -> run.any { it.value.isFocused } }
            val sixDigitRun = runs.firstOrNull { it.size == 6 }
            return (focusedRun ?: sixDigitRun ?: runs.first()).map { it.index }
        }

        fun collectRuns(
            predicate: (OtpCandidateDescriptor) -> Boolean,
            acceptRun: (List<IndexedValue<OtpCandidateDescriptor>>) -> Boolean
        ): List<List<IndexedValue<OtpCandidateDescriptor>>> {
            val runs = mutableListOf<List<IndexedValue<OtpCandidateDescriptor>>>()
            var currentRun = mutableListOf<IndexedValue<OtpCandidateDescriptor>>()
            for (item in visibleIndexed) {
                if (predicate(item.value)) {
                    currentRun.add(item)
                } else {
                    if (currentRun.size in 4..8 && acceptRun(currentRun)) {
                        runs.add(currentRun.toList())
                    }
                    currentRun = mutableListOf()
                }
            }
            if (currentRun.size in 4..8 && acceptRun(currentRun)) {
                runs.add(currentRun.toList())
            }
            return runs
        }

        // Tier 1: Contiguous 4..8 single-char boxes (optionally anchored by an adjacent explicit isOtp box
        // that omits maxlength="1" so clipboard paste works) or 4..8 explicit OTP fields.
        if (focusedEntry == null || !focusedEntry.value.isPassword) {
            val tier1Runs = collectRuns(
                predicate = { !it.isPassword && (it.isSingleCharOtpBox || it.isOtp) },
                acceptRun = { run ->
                    val hasEnabled = run.any { !it.value.isLockedOtpSibling }
                    val singleCharCount = run.count { it.value.isSingleCharOtpBox }
                    val explicitOtpCount = run.count { it.value.isOtp }
                    hasEnabled && (singleCharCount >= 3 || explicitOtpCount >= 4)
                }
            )
            if (tier1Runs.isNotEmpty()) {
                return pickBestRun(tier1Runs)
            }
        }

        // Tier 2: Anchored OTP expansion —
        // 2a: Box 1 has isOtp/isSingleCharOtpBox and siblings are numeric/tel/single-char/locked (4..8 boxes).
        // 2b: GeckoView/WebLibre 6-box TOTP where Box 1 has isOtp, isSingleCharOtpBox, or focused
        //     isNumericOrTel (numeric keypad), while unfocused Boxes 2..6 appear as plain short
        //     editable or readonly/disabled inputs (exactly 6 boxes, zero password fields).
        if (!hasVisiblePasswords || focusedEntry?.value?.isOtp == true) {
            val anchoredNumericRuns = collectRuns(
                predicate = {
                    !it.isPassword && !it.isUsername && !it.isNonLogin &&
                        (it.isOtp || it.isSingleCharOtpBox || it.isNumericOrTel || it.isLockedOtpSibling)
                },
                acceptRun = { run ->
                    val hasEnabled = run.any { !it.value.isLockedOtpSibling }
                    hasEnabled && (run.any { it.value.isOtp } || run.count { it.value.isSingleCharOtpBox } >= 3)
                }
            )
            if (anchoredNumericRuns.isNotEmpty()) {
                return pickBestRun(anchoredNumericRuns)
            }

            if (!hasVisiblePasswords) {
                val anchoredSixBoxRuns = collectRuns(
                    predicate = {
                        !it.isPassword && !it.isUsername && !it.isNonLogin &&
                            (it.isOtp || it.isSingleCharOtpBox || it.isNumericOrTel || it.isEditableText || it.isLockedOtpSibling) &&
                            it.currentTextLength <= 1
                    },
                    acceptRun = { run ->
                        val hasEnabled = run.any { !it.value.isLockedOtpSibling }
                        val hasAnchor = run.any {
                            it.value.isOtp ||
                                it.value.isSingleCharOtpBox ||
                                (it.value.isFocused && it.value.isNumericOrTel)
                        }
                        run.size == 6 && hasEnabled && hasAnchor
                    }
                )
                if (anchoredSixBoxRuns.isNotEmpty()) {
                    return pickBestRun(anchoredSixBoxRuns)
                }
            }
        }

        // Tier 3: Passwordless split OTP boxes — handles both Chromium (where page headings set
        // hasOtpPageContext) and GeckoView/WebLibre (which omits non-form heading text from AssistStructure).
        if (!hasVisiblePasswords) {
            val numericRuns = collectRuns(
                predicate = {
                    !it.isPassword && !it.isUsername && !it.isNonLogin &&
                        (it.isNumericOrTel || it.isLockedOtpSibling)
                },
                acceptRun = { run ->
                    val hasEnabledNumeric = run.any { it.value.isNumericOrTel && !it.value.isLockedOtpSibling }
                    hasEnabledNumeric && (hasOtpPageContext || run.size in 4..8)
                }
            )
            if (numericRuns.isNotEmpty()) {
                return pickBestRun(numericRuns)
            }

            if (hasOtpPageContext) {
                val genericContextRuns = collectRuns(
                    predicate = { !it.isPassword && !it.isUsername && !it.isNonLogin && (it.isEditableText || it.isLockedOtpSibling) },
                    acceptRun = { run ->
                        run.any { !it.value.isLockedOtpSibling } &&
                            (run.size == 6 || run.any { it.value.isFocused })
                    }
                )
                if (genericContextRuns.isNotEmpty()) {
                    return pickBestRun(genericContextRuns)
                }
            }
        }

        // Tier 4 & 5: Single explicit OTP field fallback
        if (focusedEntry?.value?.isOtp == true) {
            return listOf(focusedEntry.index)
        }
        if (!hasVisiblePasswords) {
            val firstOtp = visibleIndexed.firstOrNull { it.value.isOtp }
            if (firstOtp != null) return listOf(firstOtp.index)
        }
        return emptyList()
    }

    /**
     * Tentative fallback for GeckoView/WebLibre 6-box `<input type="text">` TOTP forms
     * (e.g., posteo.de) where the browser strips `autocomplete="one-time-code"`, `maxlength="1"`,
     * `inputmode="numeric"`, and page headings. Matches ONLY when the page has no visible password
     * fields, no username fields, and exactly 6 visible short (`<= 1` char) editable inputs in a
     * single contiguous run with one box focused. Callers MUST gate this behind a matching vault
     * entry with a configured TOTP secret (or an explicit manual Autofill request).
     */
    internal fun resolveBareSixBoxOtpIndices(
        candidates: List<OtpCandidateDescriptor>,
        hasVisiblePasswords: Boolean
    ): List<Int> {
        if (hasVisiblePasswords) return emptyList()
        val visibleIndexed = candidates.withIndex().filter { it.value.isVisible }
        if (visibleIndexed.isEmpty()) return emptyList()

        // Any visible username or password field disqualifies this as a bare 6-box TOTP screen.
        if (visibleIndexed.any { it.value.isPassword || it.value.isUsername }) return emptyList()

        // Count all non-search/non-chat visible inputs on screen; must be strictly 6 total.
        val formInputs = visibleIndexed.filter {
            !it.value.isNonLogin && (it.value.isEditableText || it.value.isLockedOtpSibling)
        }
        if (formInputs.size != 6) return emptyList()

        // Require all 6 inputs to be contiguous among visible candidates, short (<= 1 char),
        // with at least one enabled box and at least one focused box.
        var currentRun = mutableListOf<IndexedValue<OtpCandidateDescriptor>>()
        for (item in visibleIndexed) {
            val v = item.value
            if (!v.isNonLogin && (v.isEditableText || v.isLockedOtpSibling) && v.currentTextLength <= 1) {
                currentRun.add(item)
            } else {
                if (currentRun.size == 6) break
                currentRun = mutableListOf()
            }
        }
        if (currentRun.size != 6) return emptyList()
        val hasEnabled = currentRun.any { !it.value.isLockedOtpSibling }
        val hasFocused = currentRun.any { it.value.isFocused }
        return if (hasEnabled && hasFocused) currentRun.map { it.index } else emptyList()
    }

    private fun extractNodeText(node: AssistStructure.ViewNode): String? {
        val autofillText = node.autofillValue?.takeIf { it.isText }?.textValue?.toString()
        if (!autofillText.isNullOrEmpty()) return autofillText
        return node.text?.toString()?.takeIf { it.isNotEmpty() }
    }

    private fun extractHtmlAttributes(node: AssistStructure.ViewNode): List<Pair<String, String>> {
        val attrs = node.htmlInfo?.attributes ?: return emptyList()
        val result = ArrayList<Pair<String, String>>(attrs.size)
        for (attr in attrs) {
            val key = attr?.first?.lowercase(Locale.ROOT)?.trim() ?: continue
            val value = attr.second?.trim() ?: ""
            result.add(key to value)
        }
        return result
    }

    private const val MAX_TRAVERSAL_NODES = 4096

    private fun traverseNode(
        root: AssistStructure.ViewNode,
        action: (node: AssistStructure.ViewNode, isEffectivelyVisible: Boolean, hasCollapsedClippingAncestor: Boolean) -> Unit
    ) {
        val stack = ArrayDeque<Triple<AssistStructure.ViewNode, Boolean, Boolean>>()
        stack.addLast(Triple(root, false, false))
        var visited = 0
        while (stack.isNotEmpty() && visited < MAX_TRAVERSAL_NODES) {
            val (node, ancestorHidden, ancestorCollapsedClip) = stack.removeLast()
            visited++
            val attrs = extractHtmlAttributes(node)
            val nodeHidden = ancestorHidden ||
                node.visibility != View.VISIBLE ||
                isHiddenHtmlElement(attrs)
            val nodeCollapsedClip = ancestorCollapsedClip ||
                (isCollapsedClippingBounds(node.width, node.height) && isOverflowClippingHtmlElement(attrs))
            action(node, !nodeHidden, ancestorCollapsedClip)
            val count = try {
                node.childCount
            } catch (_: Throwable) {
                0
            }
            for (i in count - 1 downTo 0) {
                val child = try {
                    node.getChildAt(i)
                } catch (_: Throwable) {
                    null
                } ?: continue
                stack.addLast(Triple(child, nodeHidden, nodeCollapsedClip))
            }
        }
    }

    internal fun isFillableHtmlInput(
        tag: String?,
        attributes: List<Pair<String, String>>
    ): Boolean {
        val cleanTag = tag?.lowercase(Locale.ROOT)?.trim() ?: ""
        if (cleanTag != "input") return false

        for ((rawKey, rawValue) in attributes) {
            val key = rawKey.lowercase(Locale.ROOT).trim()
            val value = rawValue.lowercase(Locale.ROOT).trim()
            if (key == "type" && value in NON_TEXT_HTML_INPUT_TYPES) return false
            if ((key == "disabled" || key == "readonly" || key == "hidden") && value != "false") return false
            if (key == "aria-hidden" && value == "true") return false
        }
        return true
    }

    /**
     * Detects an HTML `<input>` that is only excluded from [isFillableHtmlInput] because it has
     * `disabled` or `readonly` (common for boxes 2..6 of split 6-digit TOTP widgets until box 1
     * is typed). Never treated as a login username or password input.
     */
    internal fun isLockedOtpSiblingHtmlInput(
        tag: String?,
        attributes: List<Pair<String, String>>
    ): Boolean {
        val cleanTag = tag?.lowercase(Locale.ROOT)?.trim() ?: ""
        if (cleanTag != "input") return false
        var hasDisabledOrReadonly = false
        for ((rawKey, rawValue) in attributes) {
            val key = rawKey.lowercase(Locale.ROOT).trim()
            val value = rawValue.lowercase(Locale.ROOT).trim()
            if (key == "type" && (value in NON_TEXT_HTML_INPUT_TYPES || value == "password" || value == "email" || value == "search")) {
                return false
            }
            if (key == "hidden" && value != "false") return false
            if (key == "aria-hidden" && value == "true") return false
            if ((key == "disabled" || key == "readonly") && value != "false") {
                hasDisabledOrReadonly = true
            }
        }
        return hasDisabledOrReadonly
    }

    private fun isLockedOtpSiblingNode(node: AssistStructure.ViewNode): Boolean {
        val htmlInfo = node.htmlInfo ?: return false
        val tag = htmlInfo.tag?.lowercase(Locale.ROOT)?.trim() ?: ""
        if (tag != "input") return false
        return isLockedOtpSiblingHtmlInput(tag, extractHtmlAttributes(node))
    }

    internal fun isHiddenHtmlElement(attributes: List<Pair<String, String>>): Boolean {
        for ((rawKey, rawValue) in attributes) {
            val key = rawKey.lowercase(Locale.ROOT).trim()
            val value = rawValue.lowercase(Locale.ROOT).trim()
            if (key == "type" && value == "hidden") return true
            if ((key == "hidden" || key == "inert") && value != "false") return true
            if (key == "aria-hidden" && value == "true") return true
            if (key == "style" && isHiddenInlineStyle(value)) {
                return true
            }
            if (key == "class") {
                val tokens = value.split(Regex("\\s+")).filter { it.isNotEmpty() }
                if (tokens.any { it in HIDDEN_CSS_CLASS_TOKENS }) {
                    return true
                }
                if ("collapse" in tokens && "show" !in tokens) {
                    return true
                }
            }
        }
        return false
    }

    /**
     * Returns true only when a clipping ancestor has real populated bounds along one axis
     * and zero size along the other (e.g. a 340×0 slide-down password wrapper). Deliberately
     * returns false for 0×0 unpopulated virtual container nodes (common on GeckoView) so
     * normal visible Tailwind `overflow-hidden` login cards are never falsely hidden.
     */
    internal fun isCollapsedClippingBounds(width: Int, height: Int): Boolean {
        return (width > 0 && height == 0) || (height > 0 && width == 0)
    }

    internal fun isOverflowClippingHtmlElement(attributes: List<Pair<String, String>>): Boolean {
        for ((rawKey, rawValue) in attributes) {
            val key = rawKey.lowercase(Locale.ROOT).trim()
            val value = rawValue.lowercase(Locale.ROOT).trim()
            if (key == "class") {
                val tokens = value.split(Regex("\\s+"))
                if (tokens.any { it in OVERFLOW_CLIP_CSS_CLASS_TOKENS }) {
                    return true
                }
            }
            if (key == "style") {
                for (decl in value.split(';')) {
                    val colonIdx = decl.indexOf(':')
                    if (colonIdx <= 0) continue
                    val prop = decl.substring(0, colonIdx).trim()
                    val propVal = decl.substring(colonIdx + 1)
                        .substringBefore("!important")
                        .trim()
                    if (prop == "overflow" || prop == "overflow-y" || prop == "overflow-x") {
                        val parts = propVal.split(Regex("\\s+"))
                        if (parts.any { it == "hidden" || it == "clip" }) {
                            return true
                        }
                    }
                }
            }
        }
        return false
    }

    private fun isHiddenInlineStyle(styleValue: String): Boolean {
        for (decl in styleValue.split(';')) {
            val colonIdx = decl.indexOf(':')
            if (colonIdx <= 0) continue
            val prop = decl.substring(0, colonIdx).trim().lowercase(Locale.ROOT)
            val rawVal = decl.substring(colonIdx + 1)
                .substringBefore("!important")
                .trim()
                .lowercase(Locale.ROOT)
            when (prop) {
                "display" -> if (rawVal == "none") return true
                "visibility" -> if (rawVal == "hidden" || rawVal == "collapse") return true
                "opacity" -> if (isCssZero(rawVal)) return true
                "height", "max-height", "width", "max-width" -> if (isCssZeroLength(rawVal)) return true
                "pointer-events" -> if (rawVal == "none") return true
                "clip-path" -> {
                    val compact = rawVal.replace(" ", "")
                    if (compact == "inset(50%)" || compact == "inset(100%)") return true
                }
                "transform" -> {
                    val compact = rawVal.replace(" ", "")
                    if (compact.contains("scale(0)") ||
                        compact.contains("scaley(0)") ||
                        compact.contains("scalex(0)")
                    ) {
                        return true
                    }
                }
            }
        }
        return false
    }

    private fun isCssZero(rawVal: String): Boolean {
        val cleaned = rawVal.removeSuffix("%").trim()
        val parsed = cleaned.toDoubleOrNull() ?: return false
        return parsed == 0.0
    }

    private val CSS_ZERO_LENGTH_REGEX = Regex("""^[+-]?(?:0+(?:\.0+)?|\.0+)(?:px|rem|em|%|vh|vw|vmin|vmax|pt|cm|mm|in|ch|ex)?$""")

    private fun isCssZeroLength(rawVal: String): Boolean {
        return CSS_ZERO_LENGTH_REGEX.matches(rawVal)
    }

    fun isFillableTextNode(node: AssistStructure.ViewNode): Boolean {
        val autofillType = node.autofillType
        if (autofillType == View.AUTOFILL_TYPE_TOGGLE ||
            autofillType == View.AUTOFILL_TYPE_LIST ||
            autofillType == View.AUTOFILL_TYPE_DATE
        ) {
            return false
        }

        val htmlInfo = node.htmlInfo
        if (htmlInfo != null) {
            val tag = htmlInfo.tag?.lowercase(Locale.ROOT)?.trim() ?: ""
            if (tag.isNotEmpty()) {
                return isFillableHtmlInput(tag, extractHtmlAttributes(node))
            }
        }

        if (!node.isEnabled) return false

        val className = node.className?.lowercase(Locale.ROOT) ?: ""
        val simpleName = className.substringAfterLast('.')
        if (simpleName in NON_INPUT_VIEW_SIMPLE_NAMES) return false
        if (simpleName.contains("checkbox") || simpleName.contains("radiobutton") ||
            simpleName.contains("switch") || simpleName.contains("togglebutton") ||
            (simpleName.endsWith("button") && !simpleName.contains("edittext"))
        ) {
            return false
        }

        if (className.contains("edittext") || className.contains("autocompletetextview")) {
            return true
        }
        if (autofillType == View.AUTOFILL_TYPE_TEXT) {
            return true
        }
        val inputTypeClass = node.inputType and InputType.TYPE_MASK_CLASS
        if (inputTypeClass == InputType.TYPE_CLASS_TEXT ||
            inputTypeClass == InputType.TYPE_CLASS_NUMBER ||
            inputTypeClass == InputType.TYPE_CLASS_PHONE
        ) {
            return true
        }
        if (!node.autofillHints.isNullOrEmpty()) {
            return true
        }
        return false
    }

    fun isEditableTextField(node: AssistStructure.ViewNode): Boolean {
        if (!isFillableTextNode(node)) return false

        val className = node.className?.lowercase(Locale.ROOT) ?: ""
        if (className.contains("edittext") || className.contains("textinputedittext") || className.contains("autocompletetextview")) {
            return true
        }

        val inputTypeClass = node.inputType and InputType.TYPE_MASK_CLASS
        if (inputTypeClass == InputType.TYPE_CLASS_TEXT ||
            inputTypeClass == InputType.TYPE_CLASS_NUMBER ||
            inputTypeClass == InputType.TYPE_CLASS_PHONE
        ) {
            return true
        }

        if (node.autofillType == View.AUTOFILL_TYPE_TEXT) {
            return true
        }

        val htmlInfo = node.htmlInfo
        if (htmlInfo != null) {
            return isFillableHtmlInput(htmlInfo.tag, extractHtmlAttributes(node))
        }

        return false
    }

    internal fun isSingleCharOtpHtmlInput(attributes: List<Pair<String, String>>): Boolean {
        for ((rawKey, rawValue) in attributes) {
            val key = rawKey.lowercase(Locale.ROOT).trim()
            val value = rawValue.lowercase(Locale.ROOT).trim()
            if (key == "maxlength" && value == "1") return true
            if (key == "size" && value == "1") return true
            if (key == "max" && value == "9") return true
            if (key == "pattern" && (value == "[0-9]" || value == "[0-9]{1}" || value == "\\d" || value == "\\d{1}" || value == "[0-9a-z]" || value == "[0-9a-za-z]")) {
                return true
            }
            if ((key == "aria-label" || key == "name" || key == "id" || key == "placeholder" || key == "class") && isSplitDigitLabel(value)) {
                return true
            }
        }
        return false
    }

    internal fun isNumericOrTelHtmlInput(attributes: List<Pair<String, String>>): Boolean {
        for ((rawKey, rawValue) in attributes) {
            val key = rawKey.lowercase(Locale.ROOT).trim()
            val value = rawValue.lowercase(Locale.ROOT).trim()
            if (key == "type" && (value == "number" || value == "tel")) return true
            if (key == "inputmode" && (value == "numeric" || value == "decimal" || value == "tel")) return true
            if (key == "pattern" && (value.contains("[0-9]") || value.contains("\\d"))) return true
        }
        return false
    }

    fun isNumericOrTelInput(node: AssistStructure.ViewNode): Boolean {
        if (!isFillableTextNode(node)) return false
        val inputTypeClass = node.inputType and InputType.TYPE_MASK_CLASS
        if (inputTypeClass == InputType.TYPE_CLASS_NUMBER || inputTypeClass == InputType.TYPE_CLASS_PHONE) {
            return true
        }
        val htmlInfo = node.htmlInfo
        if (htmlInfo != null && htmlInfo.tag?.equals("input", ignoreCase = true) == true) {
            return isNumericOrTelHtmlInput(extractHtmlAttributes(node))
        }
        return false
    }

    fun isSingleCharOtpBox(node: AssistStructure.ViewNode): Boolean {
        if (!isEditableTextField(node)) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && node.maxTextLength == 1) {
            return true
        }
        val htmlInfo = node.htmlInfo
        if (htmlInfo != null && htmlInfo.tag?.equals("input", ignoreCase = true) == true) {
            if (isSingleCharOtpHtmlInput(extractHtmlAttributes(node))) return true
        }
        val idEntry = node.idEntry?.lowercase(Locale.ROOT) ?: ""
        val hint = node.hint?.toString()?.lowercase(Locale.ROOT) ?: ""
        return isSplitDigitLabel(idEntry) || isSplitDigitLabel(hint)
    }

    private val TRAILING_OTP_BOX_INDEX_REGEX =
        Regex("""(?:otp|totp|2fa|token|code|digit|ziffer|pin|box|input|char|field)[a-z0-9_\-\s]*?(?<![0-9])([1-8])$""")
    private val LABEL_OTP_BOX_INDEX_REGEX =
        Regex("""(?:digit|ziffer|box|field|position|character)\s*#?\s*([1-8])(?:\s|$|/)""")

    /**
     * Extracts a 1-based digit index (1..8) from an isolated single-character OTP box
     * identifier or label (e.g., `totp_token_2` -> 2, `otp-6` -> 6, `Digit 3 of 6` -> 3).
     * Never misclassifies `2fa_code` or multi-digit suffixes like `code_12`.
     */
    internal fun extractSplitOtpDigitIndex(value: String?, isHumanLabel: Boolean = false): Int? {
        if (value.isNullOrBlank()) return null
        val clean = value.trim().lowercase(Locale.ROOT)
        val match = if (isHumanLabel) {
            LABEL_OTP_BOX_INDEX_REGEX.find(clean)
        } else {
            TRAILING_OTP_BOX_INDEX_REGEX.find(clean)
        }
        return match?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..8 }
    }

    private fun extractSingleCharOtpBoxIndex(node: AssistStructure.ViewNode): Int? {
        val attrs = extractHtmlAttributes(node)
        for ((key, value) in attrs) {
            if (key == "id" || key == "name") {
                extractSplitOtpDigitIndex(value, isHumanLabel = false)?.let { return it }
            }
        }
        for ((key, value) in attrs) {
            if (key == "aria-label" || key == "placeholder") {
                extractSplitOtpDigitIndex(value, isHumanLabel = true)?.let { return it }
            }
        }
        extractSplitOtpDigitIndex(node.idEntry, isHumanLabel = false)?.let { return it }
        return extractSplitOtpDigitIndex(node.hint?.toString(), isHumanLabel = true)
    }

    internal fun isSplitDigitLabel(value: String): Boolean {
        if (value.isBlank()) return false
        val clean = value.lowercase(Locale.ROOT)
        return Regex("""(otp|totp|2fa|pin|code|digit|ziffer|token)[_\-\s]?[0-9]""").containsMatchIn(clean) ||
            clean.contains("pin-box") ||
            clean.contains("otp-input") ||
            clean.contains("otp-digit") ||
            clean.contains("totp-digit") ||
            clean.contains("code-digit") ||
            clean.contains("pin-digit") ||
            clean.contains("digit-input") ||
            clean.contains("otp-box") ||
            clean.contains("totp-box") ||
            clean.contains("digit-")
    }

    internal fun isOtpPageContextText(text: String): Boolean {
        if (text.isBlank()) return false
        val clean = text.lowercase(Locale.ROOT)
        val contextKeywords = listOf(
            "zwei-faktor", "zweifaktor", "einmal-passwort", "einmalpasswort",
            "einmalcode", "einmal-code", "two-factor", "two factor", "2-factor",
            "2-step", "authenticator", "totp",
            "one-time code", "one-time password", "one-time-password",
            "verification code", "bestätigungscode", "sicherheitscode",
            "prüfcode", "pruefcode", "verifizierungscode", "6-digit", "6-stellig"
        )
        return contextKeywords.any { clean.contains(it) }
    }

    fun isOtpField(node: AssistStructure.ViewNode): Boolean {
        if (!isFillableTextNode(node)) return false
        val htmlInfo = node.htmlInfo
        if (htmlInfo != null && htmlInfo.tag?.equals("input", ignoreCase = true) == true) {
            val attributes = htmlInfo.attributes ?: emptyList()
            for (attr in attributes) {
                val key = attr?.first?.lowercase(Locale.ROOT) ?: continue
                val value = attr.second?.lowercase(Locale.ROOT) ?: ""
                if (key == "autocomplete" && (value == "one-time-code" || value.contains("one-time"))) return true
                if ((key == "name" || key == "id" || key == "placeholder" || key == "aria-label") && isOtpKeyword(value)) {
                    return true
                }
            }
        }
        return isOtpField(
            hints = node.autofillHints,
            idEntry = node.idEntry,
            hintText = node.hint?.toString()
        )
    }

    fun isOtpField(
        hints: Array<out String?>?,
        idEntry: String?,
        hintText: String?
    ): Boolean {
        if (hints != null) {
            for (hint in hints) {
                if (hint.isNullOrBlank()) continue
                if (isOtpKeyword(hint)) return true
            }
        }
        return isOtpKeyword(idEntry.orEmpty()) || isOtpKeyword(hintText.orEmpty())
    }

    private val CAMEL_SPLIT_REGEX = Regex("(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])")
    private val SHORT_OTP_TOKEN_REGEX = Regex("""(^|[^a-z0-9])(otp|totp|2fa|mfa|tan|otpcode|onetimecode)([^a-z0-9]|$)""")

    private fun isOtpKeyword(value: String): Boolean {
        if (value.isBlank()) return false
        val splitCamel = CAMEL_SPLIT_REGEX.replace(value, " ").lowercase(Locale.ROOT)
        if (SHORT_OTP_TOKEN_REGEX.containsMatchIn(splitCamel)) {
            return true
        }
        val clean = value.lowercase(Locale.ROOT)
        val phraseKeywords = listOf(
            "one-time-code", "one_time_code", "onetimecode", "one time code",
            "one-time-password", "one_time_password", "onetimepassword", "one-time password", "one time password",
            "verification_code", "verification-code", "verification code",
            "security_code", "security-code", "security code",
            "auth_code", "auth-code", "authenticator code", "authenticator",
            "confirmation code", "two-factor", "two factor", "2-step", "2 step",
            "6-digit", "six-digit", "6-stellig", "enter code", "code eingeben",
            "bestätigungscode", "sicherheitscode", "prüfcode", "pruefcode",
            "verifizierungscode", "einmalcode", "einmal-code", "einmalpasswort",
            "einmal-passwort", "einmal passwort"
        )
        return phraseKeywords.any { clean.contains(it) }
    }

    internal fun isNewPasswordPageContextText(text: String): Boolean {
        if (text.isBlank()) return false
        val clean = text.lowercase(Locale.ROOT)
        val phrases = listOf(
            "set a pin", "set your pin", "choose a pin", "choose your pin",
            "create a pin", "new pin", "change pin", "change your pin",
            "pin festlegen", "pin wählen", "pin waehlen", "pin einrichten",
            "neue pin", "neuen pin", "pin ändern", "pin aendern",
            "set a password", "set your password", "choose a password", "choose your password",
            "create a password", "new password", "change password", "change your password",
            "passwort festlegen", "passwort wählen", "passwort waehlen",
            "neues passwort", "passwort ändern", "passwort aendern",
            "définir un code pin", "nouveau code pin", "nouveau mot de passe", "modifier le mot de passe",
            "establecer un pin", "nuevo pin", "nueva contraseña", "cambiar contraseña"
        )
        return phrases.any { clean.contains(it) }
    }

    internal fun isNewPasswordScreenContext(
        activityClassName: String?,
        hasNewPasswordPageContext: Boolean
    ): Boolean {
        val cleanClass = activityClassName?.lowercase(Locale.ROOT).orEmpty()
        // Never treat Android's verify/confirm-existing-credential screens as new-password flows
        if (cleanClass.contains("confirmlock") || cleanClass.contains("confirmdevicecredential")) {
            return false
        }
        if (cleanClass.contains("chooselockpassword") ||
            cleanClass.contains("setnewpassword") ||
            cleanClass.contains("changepassword") ||
            cleanClass.contains("changepin")
        ) {
            return true
        }
        return hasNewPasswordPageContext
    }

    internal fun computeIsNewPasswordFlow(
        targetIsNewPassword: Boolean,
        targetIsConfirmPassword: Boolean,
        hasConfirmPassword: Boolean,
        isNewPasswordScreen: Boolean = false
    ): Boolean {
        return targetIsNewPassword || targetIsConfirmPassword || hasConfirmPassword || isNewPasswordScreen
    }

    internal fun isPasswordHtmlAttributeValue(key: String, value: String): Boolean {
        if (key == "type" && value == "password") return true
        if (key == "autocomplete" && (value.contains("password") || value == "current-password" || value == "new-password")) return true
        if (key == "name" || key == "id" || key == "placeholder" || key == "aria-label") {
            if (isOtpKeyword(value)) return false
            if (value.contains("password") || value.contains("passwd") || value == "pwd" ||
                value.contains("passwort") || value.contains("passcode") ||
                value.contains("contraseña") || value.contains("mot de passe") || value.contains("пароль")
            ) {
                return true
            }
        }
        return false
    }

    fun isPasswordField(node: AssistStructure.ViewNode): Boolean {
        if (!isFillableTextNode(node)) return false
        val htmlInfo = node.htmlInfo
        if (htmlInfo != null) {
            val tag = htmlInfo.tag?.lowercase(Locale.ROOT) ?: ""
            if (tag == "input") {
                val attributes = htmlInfo.attributes ?: emptyList()
                for (attr in attributes) {
                    val key = attr?.first?.lowercase(Locale.ROOT) ?: continue
                    val value = attr.second?.lowercase(Locale.ROOT) ?: ""
                    if (isPasswordHtmlAttributeValue(key, value)) return true
                }
            }
        }

        return isPasswordField(
            hints = node.autofillHints,
            inputType = node.inputType,
            idEntry = node.idEntry,
            hintText = node.hint?.toString()
        )
    }

    fun isPasswordField(
        hints: Array<out String?>?,
        inputType: Int,
        idEntry: String?,
        hintText: String?
    ): Boolean {
        if (isOtpField(hints, idEntry, hintText)) return false

        if (hints != null) {
            for (hint in hints) {
                if (hint.isNullOrBlank()) continue
                if (hint.equals(View.AUTOFILL_HINT_PASSWORD, ignoreCase = true) ||
                    hint.contains("password", ignoreCase = true)
                ) {
                    return true
                }
            }
        }

        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        val isPasswordVariation =
            (inputClass == InputType.TYPE_CLASS_TEXT && (
                variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            )) ||
            (inputClass == InputType.TYPE_CLASS_NUMBER &&
                variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        if (isPasswordVariation) return true

        val cleanId = idEntry?.lowercase(Locale.ROOT) ?: ""
        val cleanHint = hintText?.lowercase(Locale.ROOT) ?: ""

        if (cleanId.contains("password") || cleanId.contains("passwd") || cleanId.contains("pwd") || cleanId.contains("passcode")) {
            return true
        }

        if (cleanHint.contains("password") || cleanHint.contains("passcode") || cleanHint.contains("pwd") || cleanHint.contains("contraseña") || cleanHint.contains("passwort")) {
            return true
        }

        return false
    }

    fun isNewPasswordField(node: AssistStructure.ViewNode): Boolean {
        val htmlInfo = node.htmlInfo
        if (htmlInfo != null) {
            val tag = htmlInfo.tag?.lowercase(Locale.ROOT) ?: ""
            if (tag == "input") {
                val attributes = htmlInfo.attributes ?: emptyList()
                for (attr in attributes) {
                    val key = attr?.first?.lowercase(Locale.ROOT) ?: continue
                    val value = attr.second?.lowercase(Locale.ROOT) ?: ""
                    if (key == "autocomplete" && value.contains("new-password")) return true
                    if ((key == "name" || key == "id") && isNewPasswordKeyword(value)) return true
                }
            }
        }

        return isNewPasswordField(
            hints = node.autofillHints,
            idEntry = node.idEntry,
            hintText = node.hint?.toString()
        )
    }

    fun isNewPasswordField(
        hints: Array<out String?>?,
        idEntry: String?,
        hintText: String?
    ): Boolean {
        if (hints != null) {
            for (hint in hints) {
                if (hint.isNullOrBlank()) continue
                val normalized = hint.lowercase(Locale.ROOT)
                if (normalized == "newpassword" || normalized == "new-password" || normalized.contains("new_password")) {
                    return true
                }
            }
        }
        val cleanId = idEntry?.lowercase(Locale.ROOT) ?: ""
        val cleanHint = hintText?.lowercase(Locale.ROOT) ?: ""
        return isNewPasswordKeyword(cleanId) || isNewPasswordKeyword(cleanHint)
    }

    fun isConfirmPasswordField(node: AssistStructure.ViewNode): Boolean {
        val htmlInfo = node.htmlInfo
        if (htmlInfo != null) {
            val tag = htmlInfo.tag?.lowercase(Locale.ROOT) ?: ""
            if (tag == "input") {
                val attributes = htmlInfo.attributes ?: emptyList()
                for (attr in attributes) {
                    val key = attr?.first?.lowercase(Locale.ROOT) ?: continue
                    val value = attr.second?.lowercase(Locale.ROOT) ?: ""
                    if ((key == "name" || key == "id" || key == "placeholder") && isConfirmPasswordKeyword(value)) {
                        return true
                    }
                }
            }
        }
        return isConfirmPasswordField(node.idEntry, node.hint?.toString())
    }

    fun isConfirmPasswordField(idEntry: String?, hintText: String?): Boolean {
        val cleanId = idEntry?.lowercase(Locale.ROOT) ?: ""
        val cleanHint = hintText?.lowercase(Locale.ROOT) ?: ""
        return isConfirmPasswordKeyword(cleanId) || isConfirmPasswordKeyword(cleanHint)
    }

    private fun isNewPasswordKeyword(value: String): Boolean {
        if (value.isBlank()) return false
        return value.contains("new_password") ||
            value.contains("new-password") ||
            value.contains("newpassword") ||
            value.contains("new password") ||
            value.contains("create_password") ||
            value.contains("create password") ||
            value.contains("choose password") ||
            value.contains("signup_password") ||
            value.contains("register_password")
    }

    private fun isConfirmPasswordKeyword(value: String): Boolean {
        if (value.isBlank()) return false
        return value.contains("confirm_password") ||
            value.contains("confirm-password") ||
            value.contains("confirmpassword") ||
            value.contains("confirm password") ||
            value.contains("repeat_password") ||
            value.contains("repeat password") ||
            value.contains("retype") ||
            value.contains("verify password")
    }

    /**
     * Prevents Autofill from popping up credential chips on chat reply boxes, search bars,
     * and generic EditTexts. A plain editable text box without username/email hints is only
     * treated as a login username target if a password field is also on screen or the user
     * explicitly triggered manual Autofill (long-press -> Autofill).
     */
    internal fun shouldTreatFocusedFieldAsUsername(
        isUsername: Boolean,
        isEditableText: Boolean,
        hasPasswordOnScreen: Boolean,
        isManualRequest: Boolean
    ): Boolean {
        if (isUsername) return true
        return isEditableText && (hasPasswordOnScreen || isManualRequest)
    }

    /**
     * Detects Mozilla GeckoView's `defaultDimensions` fallback for hidden (`display:none`)
     * `<input type="password">` fields: GeckoView strips `<div>` ancestors from `AssistStructure`
     * and replaces empty `0x0` `getBoundingClientRect()` bounds with the full browser surface
     * bounds (e.g. 1080x2100) while visible single-line inputs report real ~48px heights (#21).
     */
    internal fun isOversizedDefaultBoundsPlaceholder(
        isBrowserContext: Boolean,
        isFocused: Boolean,
        isPassword: Boolean,
        nodeWidth: Int,
        nodeHeight: Int,
        focusedWidth: Int,
        focusedHeight: Int
    ): Boolean {
        if (!isBrowserContext || isFocused || !isPassword) return false
        if (focusedWidth <= 0 || focusedHeight <= 0) return false
        if (nodeWidth <= 0 || nodeHeight <= 0) return false
        return nodeHeight >= 300 && nodeHeight >= focusedHeight * 4
    }

    internal fun isNonLoginInput(
        inputType: Int,
        idEntry: String?,
        hintText: String?
    ): Boolean {
        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        if (inputClass == InputType.TYPE_CLASS_TEXT) {
            if ((inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0) return true
            if (variation == InputType.TYPE_TEXT_VARIATION_URI) return true
        }

        val cleanId = idEntry?.lowercase(Locale.ROOT) ?: ""
        val cleanHint = hintText?.lowercase(Locale.ROOT) ?: ""
        val nonLoginKeywords = listOf(
            "search", "query", "message", "chat", "reply", "comment",
            "composer", "compose", "caption", "status", "note", "ask meta"
        )
        return nonLoginKeywords.any { cleanId.contains(it) || cleanHint.contains(it) }
    }

    fun isUsernameField(node: AssistStructure.ViewNode): Boolean {
        if (!isFillableTextNode(node)) return false
        val htmlInfo = node.htmlInfo
        if (htmlInfo != null) {
            val tag = htmlInfo.tag?.lowercase(Locale.ROOT) ?: ""
            if (tag == "textarea") return false
            if (tag == "input") {
                val attributes = htmlInfo.attributes ?: emptyList()
                for (attr in attributes) {
                    val key = attr?.first?.lowercase(Locale.ROOT) ?: continue
                    val value = attr.second?.lowercase(Locale.ROOT) ?: ""

                    if (key == "type" && value == "search") return false
                    if (key == "type" && value == "email") return true
                    if (key == "autocomplete" && (value == "username" || value == "email" || value.contains("username") || value.contains("email"))) return true
                    if ((key == "name" || key == "id") && (value.contains("user") || value.contains("email") || value.contains("login") || value.contains("account"))) {
                        if (!value.contains("pass") && !value.contains("pwd") && !value.contains("search")) return true
                    }
                }
            }
        }

        return isUsernameField(
            hints = node.autofillHints,
            inputType = node.inputType,
            idEntry = node.idEntry,
            hintText = node.hint?.toString()
        )
    }

    fun isUsernameField(
        hints: Array<out String?>?,
        inputType: Int,
        idEntry: String?,
        hintText: String?
    ): Boolean {
        if (isPasswordField(hints, inputType, idEntry, hintText)) return false

        if (hints != null) {
            for (hint in hints) {
                if (hint.isNullOrBlank()) continue
                if (hint.equals(View.AUTOFILL_HINT_USERNAME, ignoreCase = true) ||
                    hint.equals(View.AUTOFILL_HINT_EMAIL_ADDRESS, ignoreCase = true) ||
                    hint.equals(View.AUTOFILL_HINT_PHONE, ignoreCase = true)
                ) {
                    return true
                }
            }
        }

        if (isNonLoginInput(inputType, idEntry, hintText)) return false

        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        val isEmailVariation = inputClass == InputType.TYPE_CLASS_TEXT && (
            variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
        )
        if (isEmailVariation) return true

        val cleanId = idEntry?.lowercase(Locale.ROOT) ?: ""
        val cleanHint = hintText?.lowercase(Locale.ROOT) ?: ""

        val usernameKeywords = listOf("username", "user", "email", "login", "account", "identifier", "handle", "phone", "usuario", "nutzer", "identifiant")
        if (usernameKeywords.any { cleanId.contains(it) }) {
            return true
        }

        if (usernameKeywords.any { cleanHint.contains(it) }) {
            return true
        }

        return false
    }

    /**
     * Returns true when a login identifier input specifically requests an email address
     * (rather than a generic username), used to choose between separate Username and Email
     * fields when an entry has both (#35).
     */
    fun isEmailSpecificField(node: AssistStructure.ViewNode): Boolean {
        if (!isFillableTextNode(node)) return false
        val htmlInfo = node.htmlInfo
        val htmlAttrs = if (htmlInfo != null && htmlInfo.tag?.equals("input", ignoreCase = true) == true) {
            extractHtmlAttributes(node)
        } else {
            emptyList()
        }
        return isEmailSpecificField(
            hints = node.autofillHints,
            inputType = node.inputType,
            idEntry = node.idEntry,
            hintText = node.hint?.toString(),
            htmlAttributes = htmlAttrs
        )
    }

    internal fun isEmailSpecificField(
        hints: Array<out String?>?,
        inputType: Int,
        idEntry: String?,
        hintText: String?,
        htmlAttributes: List<Pair<String, String>> = emptyList()
    ): Boolean {
        for ((rawKey, rawVal) in htmlAttributes) {
            val key = rawKey.lowercase(Locale.ROOT).trim()
            val value = rawVal.lowercase(Locale.ROOT).trim()
            if (key == "type" && value == "email") return true
            if (key == "autocomplete" && value.split(Regex("\\s+")).any { it == "email" }) return true
        }

        if (hints != null) {
            for (hint in hints) {
                if (hint.isNullOrBlank()) continue
                if (hint.equals(View.AUTOFILL_HINT_EMAIL_ADDRESS, ignoreCase = true)) {
                    return true
                }
            }
        }

        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        if (inputClass == InputType.TYPE_CLASS_TEXT && (
                variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
            )
        ) {
            return true
        }

        val labels = buildList {
            idEntry?.takeIf { it.isNotBlank() }?.let { add(it.lowercase(Locale.ROOT)) }
            hintText?.takeIf { it.isNotBlank() }?.let { add(it.lowercase(Locale.ROOT)) }
            for ((rawKey, rawVal) in htmlAttributes) {
                val key = rawKey.lowercase(Locale.ROOT).trim()
                if (key == "name" || key == "id" || key == "placeholder" || key == "aria-label") {
                    if (rawVal.isNotBlank()) add(rawVal.lowercase(Locale.ROOT))
                }
            }
        }
        val mentionsEmail = labels.any { it.contains("email") || it.contains("e-mail") }
        val mentionsUsername = labels.any { it.contains("username") || it.contains("user name") || it.contains("benutzername") }
        return mentionsEmail && !mentionsUsername
    }
}
