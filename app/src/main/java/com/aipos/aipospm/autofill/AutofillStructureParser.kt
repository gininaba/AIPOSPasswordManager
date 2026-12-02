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
    val webDomain: String?,
    val packageName: String?,
    val isNewPasswordFlow: Boolean = false,
    val focusedId: AutofillId? = null,
    val usernameText: String? = null,
    val passwordText: String? = null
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

    val TRUSTED_BROWSER_PACKAGES = setOf(
        "com.android.chrome",
        "com.chrome.beta",
        "com.chrome.dev",
        "com.chrome.canary",
        "org.mozilla.firefox",
        "org.mozilla.firefox_beta",
        "org.mozilla.fenix",
        "org.mozilla.focus",
        "org.mozilla.klar",
        "io.github.forkmaintainers.iceraven",
        "us.spotco.fennec_dos",
        "com.brave.browser",
        "com.brave.browser_beta",
        "com.brave.browser_nightly",
        "com.microsoft.emmx",
        "com.opera.browser",
        "com.opera.mini.native",
        "com.opera.gx",
        "com.vivaldi.browser",
        "com.duckduckgo.mobile.android",
        "com.sec.android.app.sbrowser",
        "com.kiwibrowser.browser",
        "org.cromite.cromite",
        "app.vanadium.browser",
        "org.torproject.torbrowser",
        "eu.weblibre.gecko",
        "eu.weblibre.gecko.alpha"
    )

    private data class CandidateNode(
        val autofillId: AutofillId,
        val isFocused: Boolean,
        val isVisible: Boolean,
        val isPassword: Boolean,
        val isNewPassword: Boolean,
        val isConfirmPassword: Boolean,
        val isUsername: Boolean,
        val isOtp: Boolean,
        val isSingleCharOtpBox: Boolean,
        val isEditableText: Boolean,
        val isNonLogin: Boolean,
        val currentText: String?
    )

    fun parse(structure: AssistStructure, isManualRequest: Boolean = false): ParsedAutofillStructure {
        var foundWebDomain: String? = null
        val packageName = structure.activityComponent?.packageName
        val allowWebDomain = packageName != null && packageName in TRUSTED_BROWSER_PACKAGES
        val candidates = mutableListOf<CandidateNode>()

        for (i in 0 until structure.windowNodeCount) {
            val windowNode = structure.getWindowNodeAt(i)
            val root = windowNode.rootViewNode ?: continue

            traverseNode(root) { node ->
                if (allowWebDomain && foundWebDomain.isNullOrBlank() && !node.webDomain.isNullOrBlank()) {
                    val scheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        node.webScheme?.lowercase(Locale.ROOT)
                    } else null
                    // Accept null or blank webScheme (GeckoView / WebLibre can report "" on partial updates)
                    if (scheme.isNullOrBlank() || scheme == "https" || scheme == "http") {
                        foundWebDomain = node.webDomain
                    }
                }

                val autofillId = node.autofillId ?: return@traverseNode
                val isVisible = node.visibility == View.VISIBLE
                val isPwd = isPasswordField(node)
                val isNewPwd = if (isPwd) isNewPasswordField(node) else false
                val isConfirmPwd = if (isPwd) isConfirmPasswordField(node) else false
                val isOtp = if (isPwd) false else isOtpField(node)
                val isSingleCharBox = if (isPwd) false else isSingleCharOtpBox(node)
                val isUser = if (isPwd || isOtp || isSingleCharBox) false else isUsernameField(node)
                val isEditable = isEditableTextField(node)
                val isNonLogin = if (isPwd || isOtp || isUser) false else isNonLoginInput(
                    inputType = node.inputType,
                    idEntry = node.idEntry,
                    hintText = node.hint?.toString()
                )

                if (isPwd || isUser || isOtp || isSingleCharBox || isEditable) {
                    candidates.add(
                        CandidateNode(
                            autofillId = autofillId,
                            isFocused = node.isFocused,
                            isVisible = isVisible,
                            isPassword = isPwd,
                            isNewPassword = isNewPwd,
                            isConfirmPassword = isConfirmPwd,
                            isUsername = isUser,
                            isOtp = isOtp,
                            isSingleCharOtpBox = isSingleCharBox,
                            isEditableText = isEditable,
                            isNonLogin = isNonLogin,
                            currentText = extractNodeText(node)
                        )
                    )
                }
            }
        }

        val focusedCandidate = candidates.firstOrNull { it.isFocused }
        val passwordCandidates = candidates.filter { it.isPassword }

        // Detect OTP / 2FA fields (either split 4..8 single-char boxes like eBay or explicit single OTP field)
        val splitOtpBoxes = extractSplitOtpGroup(candidates)
        val explicitOtpFields = candidates.filter { it.isOtp }.map { it.autofillId }

        val otpFieldIds: List<AutofillId> = when {
            splitOtpBoxes.isNotEmpty() && (focusedCandidate == null || !focusedCandidate.isPassword) -> splitOtpBoxes
            explicitOtpFields.size in 4..8 && passwordCandidates.isEmpty() -> explicitOtpFields
            focusedCandidate?.isOtp == true -> listOf(focusedCandidate.autofillId)
            explicitOtpFields.isNotEmpty() && passwordCandidates.isEmpty() -> listOf(explicitOtpFields.first())
            else -> emptyList()
        }

        // If this screen is clearly an OTP verification step (no password fields), do not confuse OTP boxes with username
        if (otpFieldIds.isNotEmpty() && passwordCandidates.isEmpty()) {
            return ParsedAutofillStructure(
                usernameId = null,
                passwordId = null,
                confirmPasswordId = null,
                otpFieldIds = otpFieldIds,
                webDomain = foundWebDomain,
                packageName = packageName,
                isNewPasswordFlow = false,
                focusedId = focusedCandidate?.autofillId,
                usernameText = null,
                passwordText = null
            )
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
        val isNewPasswordFlow = computeIsNewPasswordFlow(
            targetIsNewPassword = targetPassword?.isNewPassword == true,
            targetIsConfirmPassword = targetPassword?.isConfirmPassword == true,
            hasConfirmPassword = confirmPassword != null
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
            passwordText = targetPassword?.currentText?.takeIf { it.isNotEmpty() }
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
        if (currentPackage !in TRUSTED_BROWSER_PACKAGES) return null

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

    private fun extractSplitOtpGroup(candidates: List<CandidateNode>): List<AutofillId> {
        val runs = mutableListOf<List<CandidateNode>>()
        var currentRun = mutableListOf<CandidateNode>()

        for (c in candidates) {
            if (c.isSingleCharOtpBox) {
                currentRun.add(c)
            } else {
                if (currentRun.size in 4..8) {
                    runs.add(currentRun.toList())
                }
                currentRun = mutableListOf()
            }
        }
        if (currentRun.size in 4..8) {
            runs.add(currentRun.toList())
        }

        if (runs.isEmpty()) return emptyList()
        // Prefer the run containing the focused box, or a 6-digit run (standard TOTP length)
        val focusedRun = runs.firstOrNull { run -> run.any { it.isFocused } }
        val sixDigitRun = runs.firstOrNull { it.size == 6 }
        return (focusedRun ?: sixDigitRun ?: runs.first()).map { it.autofillId }
    }

    private fun extractNodeText(node: AssistStructure.ViewNode): String? {
        val autofillText = node.autofillValue?.takeIf { it.isText }?.textValue?.toString()
        if (!autofillText.isNullOrEmpty()) return autofillText
        return node.text?.toString()?.takeIf { it.isNotEmpty() }
    }

    private const val MAX_TRAVERSAL_NODES = 4096

    private fun traverseNode(root: AssistStructure.ViewNode, action: (AssistStructure.ViewNode) -> Unit) {
        val stack = ArrayDeque<AssistStructure.ViewNode>()
        stack.addLast(root)
        var visited = 0
        while (stack.isNotEmpty() && visited < MAX_TRAVERSAL_NODES) {
            val node = stack.removeLast()
            visited++
            action(node)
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
                stack.addLast(child)
            }
        }
    }

    fun isEditableTextField(node: AssistStructure.ViewNode): Boolean {
        val className = node.className?.lowercase(Locale.ROOT) ?: ""
        if (className.contains("edittext") || className.contains("textinputedittext")) {
            return true
        }

        val inputTypeClass = node.inputType and InputType.TYPE_MASK_CLASS
        if (inputTypeClass == InputType.TYPE_CLASS_TEXT || inputTypeClass == InputType.TYPE_CLASS_NUMBER) {
            return true
        }

        val htmlInfo = node.htmlInfo
        if (htmlInfo != null) {
            val tag = htmlInfo.tag?.lowercase(Locale.ROOT) ?: ""
            if (tag == "input") {
                val typeAttr = htmlInfo.attributes
                    ?.firstOrNull { it?.first?.equals("type", ignoreCase = true) == true }
                    ?.second?.lowercase(Locale.ROOT) ?: "text"
                if (typeAttr != "hidden" && typeAttr != "submit" && typeAttr != "button" && typeAttr != "checkbox" && typeAttr != "radio") {
                    return true
                }
            }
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
            val attrs = htmlInfo.attributes ?: emptyList()
            val maxLen = attrs.firstOrNull { it?.first?.equals("maxlength", ignoreCase = true) == true }?.second?.trim()
            if (maxLen == "1") return true
            val ariaLabel = attrs.firstOrNull { it?.first?.equals("aria-label", ignoreCase = true) == true }?.second?.lowercase(Locale.ROOT) ?: ""
            if (isSplitDigitLabel(ariaLabel)) return true
        }
        val idEntry = node.idEntry?.lowercase(Locale.ROOT) ?: ""
        val hint = node.hint?.toString()?.lowercase(Locale.ROOT) ?: ""
        return isSplitDigitLabel(idEntry) || isSplitDigitLabel(hint)
    }

    internal fun isSplitDigitLabel(value: String): Boolean {
        if (value.isBlank()) return false
        val clean = value.lowercase(Locale.ROOT)
        return Regex("""(otp|totp|2fa|pin|code|digit|ziffer)[_\-\s]?[0-9]""").containsMatchIn(clean) ||
            clean.contains("pin-box") ||
            clean.contains("otp-input") ||
            clean.contains("digit-")
    }

    fun isOtpField(node: AssistStructure.ViewNode): Boolean {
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
            "verification_code", "verification-code", "verification code",
            "security_code", "security-code", "security code",
            "auth_code", "auth-code", "authenticator code", "authenticator",
            "confirmation code", "two-factor", "two factor", "2-step", "2 step",
            "6-digit", "six-digit", "6-stellig", "enter code", "code eingeben",
            "bestätigungscode", "sicherheitscode", "prüfcode", "pruefcode",
            "verifizierungscode", "einmalcode", "einmal-code", "einmalpasswort"
        )
        return phraseKeywords.any { clean.contains(it) }
    }

    internal fun computeIsNewPasswordFlow(
        targetIsNewPassword: Boolean,
        targetIsConfirmPassword: Boolean,
        hasConfirmPassword: Boolean
    ): Boolean {
        return targetIsNewPassword || targetIsConfirmPassword || hasConfirmPassword
    }

    internal fun isPasswordHtmlAttributeValue(key: String, value: String): Boolean {
        if (key == "type" && value == "password") return true
        if (key == "autocomplete" && (value.contains("password") || value == "current-password" || value == "new-password")) return true
        if (key == "name" || key == "id" || key == "placeholder" || key == "aria-label") {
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

        val variation = inputType and InputType.TYPE_MASK_VARIATION
        val isPasswordVariation = variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
            variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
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

    internal fun isNonLoginInput(
        inputType: Int,
        idEntry: String?,
        hintText: String?
    ): Boolean {
        if ((inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0) return true
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        if (variation == InputType.TYPE_TEXT_VARIATION_URI) return true

        val cleanId = idEntry?.lowercase(Locale.ROOT) ?: ""
        val cleanHint = hintText?.lowercase(Locale.ROOT) ?: ""
        val nonLoginKeywords = listOf(
            "search", "query", "message", "chat", "reply", "comment",
            "composer", "compose", "caption", "status", "note", "ask meta"
        )
        return nonLoginKeywords.any { cleanId.contains(it) || cleanHint.contains(it) }
    }

    fun isUsernameField(node: AssistStructure.ViewNode): Boolean {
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

        val variation = inputType and InputType.TYPE_MASK_VARIATION
        val isEmailVariation = variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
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
}
