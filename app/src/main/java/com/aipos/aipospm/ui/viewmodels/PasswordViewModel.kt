package com.aipos.aipospm.ui.viewmodels

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.aipos.aipospm.data.ApiKeyEntry
import com.aipos.aipospm.data.AppDatabase
import com.aipos.aipospm.data.AppIconManager
import com.aipos.aipospm.data.AppIconPreset
import com.aipos.aipospm.data.Category
import com.aipos.aipospm.data.CategoryType
import com.aipos.aipospm.data.CustomFieldType
import com.aipos.aipospm.data.DefaultLandingTab
import com.aipos.aipospm.data.EntryFieldCodec
import com.aipos.aipospm.data.PasskeyEntry
import com.aipos.aipospm.data.PasswordEntry
import com.aipos.aipospm.data.SortOption
import com.aipos.aipospm.data.VaultCustomField
import com.aipos.aipospm.data.VaultPreferencesManager
import com.aipos.aipospm.security.BackupManager
import com.aipos.aipospm.security.BiometricHelper
import com.aipos.aipospm.security.CryptoManager
import com.aipos.aipospm.security.CsvVaultExporter
import com.aipos.aipospm.security.EmergencyPdfExporter
import com.aipos.aipospm.security.EncryptedVaultException
import com.aipos.aipospm.security.KdbxCredentialsRequiredException
import com.aipos.aipospm.security.KdbxHeaderSafetyValidator
import com.aipos.aipospm.security.KdbxVaultExporter
import com.aipos.aipospm.security.KdbxVaultImporter
import com.aipos.aipospm.security.MasterPasswordManager
import com.aipos.aipospm.security.PasswordBreachChecker
import com.aipos.aipospm.security.PdfApiKeyItem
import com.aipos.aipospm.security.PdfEmergencySheetData
import com.aipos.aipospm.security.PdfExportOptions
import com.aipos.aipospm.security.PdfPasskeySummaryItem
import com.aipos.aipospm.security.PdfPasswordItem
import com.aipos.aipospm.security.PortableApiKeyRecord
import com.aipos.aipospm.security.PortablePasswordRecord
import com.aipos.aipospm.security.SessionAuditCache
import com.aipos.aipospm.security.VaultImportBundle
import com.aipos.aipospm.security.VaultImportParser
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStreamWriter

// Classes for backup payload structure (Gson reflection — kept verbatim under R8)
@androidx.annotation.Keep
data class BackupPayload(
    val version: Int?,
    val categories: List<CategoryBackup>?,
    val passwords: List<PasswordBackup>?,
    val apiKeys: List<ApiKeyBackup>?,
    val passkeys: List<PasskeyBackup>? = null,
    val appSettings: AppSettingsBackup? = null
)

@androidx.annotation.Keep
data class AppSettingsBackup(
    val autoLockTimeout: Int? = null,
    val screenSecurityEnabled: Boolean? = null,
    // Legacy v1.8.0-beta.1/.2 field kept nullable for backward-compatible Gson backup deserialization
    val protectLockScreenEnabled: Boolean? = null,
    val biometricEnabled: Boolean? = null,
    val passwordSortOption: String? = null,
    val passwordPinFavorites: Boolean? = null,
    val apiKeySortOption: String? = null,
    val apiKeyPinFavorites: Boolean? = null,
    val swipeToDeleteEnabled: Boolean? = null,
    val autofillSavePromptEnabled: Boolean? = null,
    val autofillSaveExceptions: List<String>? = null,
    val trustedAutofillAppLinks: List<String>? = null,
    val themeMode: String? = null,
    val dynamicColorEnabled: Boolean? = null,
    val startupSplashEnabled: Boolean? = null,
    val defaultLandingTab: String? = null,
    val appIconPreset: String? = null
)

@androidx.annotation.Keep
data class CustomFieldBackup(
    val label: String?,
    val value: String?,
    val type: String? = null
)

@androidx.annotation.Keep
data class CategoryBackup(
    val id: Int?,
    val name: String?,
    val createdAt: Long?,
    val type: String? = null
)

@androidx.annotation.Keep
data class PasswordBackup(
    val id: Int?,
    val title: String?,
    val username: String?,
    val plaintext: String?,
    val url: String?,
    val notes: String?,
    val categoryId: Int?,
    val isFavorite: Boolean?,
    val createdAt: Long?,
    val updatedAt: Long?,
    val plaintextTotp: String? = null,
    val customOrder: Int? = null,
    val icon: String? = null,
    val excludeFromAudit: Boolean? = null,
    val email: String? = null,
    val additionalUrls: List<String>? = null,
    val customFields: List<CustomFieldBackup>? = null
)

@androidx.annotation.Keep
data class ApiKeyBackup(
    val id: Int?,
    val serviceName: String?,
    val plaintext: String?,
    val notes: String?,
    val categoryId: Int?,
    val isFavorite: Boolean?,
    val createdAt: Long?,
    val updatedAt: Long?,
    val customOrder: Int? = null,
    val icon: String? = null,
    val customFields: List<CustomFieldBackup>? = null
)

@androidx.annotation.Keep
data class PasskeyBackup(
    val credentialId: String?,
    val rpId: String?,
    val rpName: String?,
    val userHandle: String?,
    val userName: String?,
    val userDisplayName: String?,
    val plaintextPrivateKey: String?,
    val publicKeyCose: String?,
    val signCount: Long?,
    val createdAt: Long?,
    val lastUsedAt: Long?
)

data class VaultAudit(
    val compromisedIds: Set<Int> = emptySet(),
    val reusedIds: Set<Int> = emptySet(),
    val auditableCount: Int = 0
)

sealed class VaultImportResult {
    data class Success(
        val count: Int,
        val passkeyCount: Int = 0,
        val skippedPasskeyCount: Int = 0,
        val unsupportedPasskeyCount: Int = 0,
        val isEncryptedSource: Boolean = false
    ) : VaultImportResult()
    data class NeedsKdbxCredentials(
        val uri: Uri,
        val fileName: String?
    ) : VaultImportResult()
    data class EncryptedExport(val message: String) : VaultImportResult()
    data class Empty(val message: String) : VaultImportResult()
    data class Error(val message: String) : VaultImportResult()
}

@androidx.compose.runtime.Immutable
data class PasswordUiState(
    val selectedPassword: PasswordEntry? = null,
    val decryptedPassword: String = "",
    val decryptedTotpSecret: String = "",
    val decryptedNotes: String = "",
    val decryptedCustomFields: List<VaultCustomField> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val saveSuccess: Boolean = false
)

class PasswordViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    private val passwordDao = db.passwordDao()
    private val cryptoManager = CryptoManager.shared
    private val backupManager = BackupManager.shared
    private val gson = com.google.gson.Gson()
    private val vaultPrefs = VaultPreferencesManager.getInstance(application)
    private val sessionAuditCache = SessionAuditCache()

    fun clearDecryptionCache() {
        sessionAuditCache.clearAndRotateKey()
    }

    private val _sortOption = MutableStateFlow(vaultPrefs.getPasswordSortOption())
    val sortOption: StateFlow<SortOption> = _sortOption.asStateFlow()

    private val _pinFavorites = MutableStateFlow(vaultPrefs.getPasswordPinFavorites())
    val pinFavorites: StateFlow<Boolean> = _pinFavorites.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            PasswordBreachChecker.init(application)
            // Auto-purge items in trash older than 30 days
            val thirtyDaysAgo = System.currentTimeMillis() - (30L * 24 * 60 * 60 * 1000)
            passwordDao.purgeOldDeletedPasswords(thirtyDaysAgo)
        }
        viewModelScope.launch {
            db.categoryDao().getCategoriesByType(CategoryType.PASSWORD.name).collect { cats ->
                val selected = _selectedCategoryIdFilter.value
                if (selected != null && cats.none { it.id == selected }) {
                    _selectedCategoryIdFilter.value = null
                }
            }
        }
    }

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategoryIdFilter = MutableStateFlow<Int?>(null)
    val selectedCategoryIdFilter: StateFlow<Int?> = _selectedCategoryIdFilter.asStateFlow()

    private val _showCompromisedOnlyFilter = MutableStateFlow(false)
    val showCompromisedOnlyFilter: StateFlow<Boolean> = _showCompromisedOnlyFilter.asStateFlow()

    private val _showReusedOnlyFilter = MutableStateFlow(false)
    val showReusedOnlyFilter: StateFlow<Boolean> = _showReusedOnlyFilter.asStateFlow()

    @OptIn(kotlinx.coroutines.FlowPreview::class)
    val vaultAudit: StateFlow<VaultAudit> = passwordDao.getAllPasswords()
        .debounce(300L)
        .map { list ->
            val appContext = getApplication<Application>()
            val compIds = mutableSetOf<Int>()
            val hmacMap = mutableMapOf<String, MutableList<Int>>()
            var auditableCount = 0

            // Retry up to 3 times if clearAndRotateKey() runs concurrently mid-pass so hmacMap
            // never mixes digests computed under different ephemeral HMAC keys.
            for (attempt in 0 until 3) {
                compIds.clear()
                hmacMap.clear()
                auditableCount = 0
                val passGen = sessionAuditCache.currentGeneration()
                var rotatedMidPass = false

                for (entry in list) {
                    if (entry.excludeFromAudit) continue
                    if (entry.encryptedPassword.isBlank() || entry.iv.isBlank()) continue
                    val cacheKey = "${entry.encryptedPassword}:${entry.iv}"
                    val digest = sessionAuditCache.getOrCompute(
                        cacheKey = cacheKey,
                        decryptBytes = { cryptoManager.decryptToBytes(entry.encryptedPassword, entry.iv) },
                        isBreachedBytes = { bytes -> PasswordBreachChecker.isPasswordBytesBreached(appContext, bytes) }
                    )
                    if (sessionAuditCache.currentGeneration() != passGen) {
                        rotatedMidPass = true
                        break
                    }
                    if (!digest.isAuditable) continue

                    auditableCount++
                    if (digest.isBreached) {
                        compIds.add(entry.id)
                    }
                    if (digest.hmacHex.isNotEmpty()) {
                        hmacMap.getOrPut(digest.hmacHex) { mutableListOf() }.add(entry.id)
                    }
                }

                if (!rotatedMidPass && sessionAuditCache.currentGeneration() == passGen) {
                    break
                }
            }

            val rIds = hmacMap.filter { it.value.size > 1 }.values.flatten().toSet()
            VaultAudit(
                compromisedIds = compIds,
                reusedIds = rIds,
                auditableCount = auditableCount
            )
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), VaultAudit())

    val breachedPasswordCount: StateFlow<Int> = vaultAudit
        .map { it.compromisedIds.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val reusedPasswordCount: StateFlow<Int> = vaultAudit
        .map { it.reusedIds.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val uniqueIssueCount: StateFlow<Int> = vaultAudit
        .map { (it.compromisedIds union it.reusedIds).size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val auditablePasswordCount: StateFlow<Int> = vaultAudit
        .map { it.auditableCount }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val reusedPasswordIds: StateFlow<Set<Int>> = vaultAudit
        .map { it.reusedIds }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val compromisedPasswordIds: StateFlow<Set<Int>> = vaultAudit
        .map { it.compromisedIds }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    private data class PasswordFilterSortParams(
        val query: String,
        val categoryId: Int?,
        val compFilter: Pair<Boolean, Set<Int>>,
        val reusedFilter: Pair<Boolean, Set<Int>>,
        val sort: SortOption,
        val pinFavorites: Boolean
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val passwordFilterState = combine(
        _searchQuery,
        _selectedCategoryIdFilter,
        _showCompromisedOnlyFilter,
        _showReusedOnlyFilter,
        vaultAudit
    ) { query, categoryId, compromisedOnly, reusedOnly, audit ->
        Triple(
            query,
            categoryId,
            Pair(
                compromisedOnly to if (compromisedOnly) audit.compromisedIds else emptySet(),
                reusedOnly to if (reusedOnly) audit.reusedIds else emptySet()
            )
        )
    }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    val passwords: StateFlow<List<PasswordEntry>> = combine(
        passwordFilterState,
        _sortOption,
        _pinFavorites
    ) { (query, categoryId, filterPair), sort, pinFav ->
        PasswordFilterSortParams(
            query = query,
            categoryId = categoryId,
            compFilter = filterPair.first,
            reusedFilter = filterPair.second,
            sort = sort,
            pinFavorites = pinFav
        )
    }.flatMapLatest { params ->
        val baseFlow = if (params.query.isBlank()) {
            passwordDao.getAllPasswords()
        } else {
            passwordDao.searchPasswords(params.query)
        }
        baseFlow.map { list ->
            var filtered = list
            if (params.categoryId != null) {
                filtered = filtered.filter { it.categoryId == params.categoryId }
            }
            if (params.compFilter.first) {
                filtered = filtered.filter { it.id in params.compFilter.second }
            }
            if (params.reusedFilter.first) {
                filtered = filtered.filter { it.id in params.reusedFilter.second }
            }
            sortPasswordList(filtered, params.sort, params.pinFavorites)
        }
    }.flowOn(Dispatchers.Default)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private fun sortPasswordList(list: List<PasswordEntry>, sort: SortOption, pinFavorites: Boolean): List<PasswordEntry> {
        val baseComparator: Comparator<PasswordEntry> = when (sort) {
            SortOption.NAME_ASC -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            SortOption.NAME_DESC -> compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.title }
            SortOption.UPDATED_DESC -> compareByDescending { it.updatedAt }
            SortOption.CREATED_DESC -> compareByDescending { it.createdAt }
            SortOption.CREATED_ASC -> compareBy { it.createdAt }
            SortOption.CUSTOM -> compareBy<PasswordEntry> { it.customOrder }.thenByDescending { it.updatedAt }.thenBy { it.id }
        }
        return if (pinFavorites) {
            list.sortedWith(compareByDescending<PasswordEntry> { it.isFavorite }.then(baseComparator))
        } else {
            list.sortedWith(baseComparator)
        }
    }

    fun setSortOption(option: SortOption) {
        _sortOption.value = option
        vaultPrefs.setPasswordSortOption(option)
    }

    fun setPinFavorites(pin: Boolean) {
        _pinFavorites.value = pin
        vaultPrefs.setPasswordPinFavorites(pin)
    }

    fun refreshPreferencesFromStorage() {
        _sortOption.value = vaultPrefs.getPasswordSortOption()
        _pinFavorites.value = vaultPrefs.getPasswordPinFavorites()
    }

    fun reorderPasswords(items: List<PasswordEntry>, fromIndex: Int, toIndex: Int) {
        if (fromIndex == toIndex || fromIndex !in items.indices || toIndex !in items.indices) return
        val reordered = items.toMutableList()
        val movedItem = reordered.removeAt(fromIndex)
        reordered.add(toIndex, movedItem)
        viewModelScope.launch(Dispatchers.IO) {
            db.withTransaction {
                val allPasswords = passwordDao.getActivePasswordsList()
                val sortedAll = sortPasswordList(allPasswords, SortOption.CUSTOM, pinFavorites = _pinFavorites.value)
                val itemIds = items.map { it.id }.toSet()
                val fullIndices = sortedAll.mapIndexedNotNull { index, entry ->
                    if (entry.id in itemIds) index else null
                }
                if (fullIndices.size == reordered.size) {
                    val updatedFullList = sortedAll.toMutableList()
                    for (i in fullIndices.indices) {
                        updatedFullList[fullIndices[i]] = reordered[i]
                    }
                    updatedFullList.forEachIndexed { index, entry ->
                        if (entry.customOrder != index) {
                            passwordDao.updatePasswordOrder(entry.id, index)
                        }
                    }
                } else {
                    reordered.forEachIndexed { index, entry ->
                        if (entry.customOrder != index) {
                            passwordDao.updatePasswordOrder(entry.id, index)
                        }
                    }
                }
            }
        }
    }

    fun movePassword(items: List<PasswordEntry>, currentIndex: Int, direction: Int) {
        val targetIndex = currentIndex + direction
        if (currentIndex in items.indices && targetIndex in items.indices) {
            reorderPasswords(items, currentIndex, targetIndex)
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectCategoryFilter(categoryId: Int?) {
        _selectedCategoryIdFilter.value = categoryId
        _showCompromisedOnlyFilter.value = false
        _showReusedOnlyFilter.value = false
    }

    fun setShowCompromisedOnlyFilter(showOnly: Boolean) {
        _showCompromisedOnlyFilter.value = showOnly
        if (showOnly) {
            _selectedCategoryIdFilter.value = null
            _showReusedOnlyFilter.value = false
        }
    }

    fun setShowReusedOnlyFilter(showOnly: Boolean) {
        _showReusedOnlyFilter.value = showOnly
        if (showOnly) {
            _selectedCategoryIdFilter.value = null
            _showCompromisedOnlyFilter.value = false
        }
    }

    val passwordCount: StateFlow<Int> = passwordDao.getPasswordCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val favoritePasswords: StateFlow<List<PasswordEntry>> = passwordDao.getFavoritePasswords()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val deletedPasswords: StateFlow<List<PasswordEntry>> = passwordDao.getDeletedPasswords()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val deletedPasswordCount: StateFlow<Int> = passwordDao.getDeletedPasswordCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _uiState = MutableStateFlow(PasswordUiState())
    val uiState: StateFlow<PasswordUiState> = _uiState.asStateFlow()

    fun savePassword(
        id: Int? = null,
        title: String,
        username: String,
        password: String,
        url: String,
        notes: String,
        categoryId: Int?,
        isFavorite: Boolean,
        totpSecret: String? = null,
        icon: String? = null,
        excludeFromAudit: Boolean = false,
        email: String = "",
        additionalUrls: List<String> = emptyList(),
        customFields: List<VaultCustomField> = emptyList()
    ) {
        viewModelScope.launch {
            try {
                data class EncryptedSaveFields(
                    val encPw: String,
                    val pwIv: String,
                    val encTotp: String?,
                    val totpIv: String?,
                    val encNotes: String,
                    val notesIv: String,
                    val encCustomFields: String,
                    val customFieldsIv: String
                )
                val cleanUrl = url.trim()
                val encodedAdditionalUrls = EntryFieldCodec.encodeAdditionalUrls(cleanUrl, additionalUrls)
                val encryptedFields = withContext(Dispatchers.Default) {
                    val (enc, pwIv) = cryptoManager.encrypt(password)
                    val totpPair: Pair<String, String>? = if (!totpSecret.isNullOrBlank()) {
                        cryptoManager.encrypt(totpSecret)
                    } else null
                    val (encNotes, notesIv) = cryptoManager.encryptOptional(notes)
                    val encodedCustomFields = EntryFieldCodec.encodeCustomFields(customFields)
                    val (encCf, cfIv) = cryptoManager.encryptOptional(encodedCustomFields)
                    EncryptedSaveFields(
                        encPw = enc,
                        pwIv = pwIv,
                        encTotp = totpPair?.first,
                        totpIv = totpPair?.second,
                        encNotes = encNotes,
                        notesIv = notesIv,
                        encCustomFields = encCf,
                        customFieldsIv = cfIv
                    )
                }

                val existing = if (id != null && id > 0) {
                    val selected = _uiState.value.selectedPassword
                    if (selected != null && selected.id == id) {
                        selected
                    } else {
                        passwordDao.getPasswordByIdSync(id)
                    }
                } else null

                if (existing != null) {
                    sessionAuditCache.invalidate("${existing.encryptedPassword}:${existing.iv}")
                }

                val now = System.currentTimeMillis()
                val createdAt = existing?.createdAt ?: now
                val customOrder = existing?.customOrder ?: 0

                val entry = PasswordEntry(
                    id = id ?: 0,
                    title = title,
                    username = username,
                    encryptedPassword = encryptedFields.encPw,
                    iv = encryptedFields.pwIv,
                    url = cleanUrl,
                    notes = "",
                    categoryId = categoryId,
                    isFavorite = isFavorite,
                    createdAt = createdAt,
                    updatedAt = now,
                    encryptedTotpSecret = encryptedFields.encTotp,
                    totpIv = encryptedFields.totpIv,
                    customOrder = customOrder,
                    icon = icon,
                    excludeFromAudit = excludeFromAudit,
                    encryptedNotes = encryptedFields.encNotes,
                    notesIv = encryptedFields.notesIv,
                    email = email.trim(),
                    additionalUrlsJson = encodedAdditionalUrls,
                    encryptedCustomFields = encryptedFields.encCustomFields,
                    customFieldsIv = encryptedFields.customFieldsIv
                )
                if (id != null) {
                    passwordDao.updatePassword(entry)
                } else {
                    passwordDao.insertPassword(entry)
                }
                _uiState.value = _uiState.value.copy(saveSuccess = true, error = null)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = "Failed to save: ${e.message}")
            }
        }
    }

    fun isPasswordBreached(password: String): Boolean {
        return PasswordBreachChecker.isPasswordBreached(getApplication(), password)
    }

    fun exportBackup(
        uri: Uri,
        password: String,
        includeAppSettings: Boolean = true,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                // Step 1: Fetch data from Room.
                // Room 2.7 is main-safe — do NOT wrap these calls in withContext(Dispatchers.IO).
                val categoriesList = db.categoryDao().getAllCategoriesSync()
                val passwordsList = passwordDao.getAllPasswords().first()
                val apiKeysList = db.apiKeyDao().getAllApiKeys().first()
                val passkeysList = db.passkeyDao().getActivePasskeysList()

                // Step 2: Decrypt Keystore-encrypted secrets into plaintext for the backup on Dispatchers.Default.
                // Fail loudly if any credential fails to decrypt so we never export silent data loss.
                data class ExportBundle(
                    val categories: List<CategoryBackup>,
                    val passwords: List<PasswordBackup>,
                    val apiKeys: List<ApiKeyBackup>,
                    val passkeys: List<PasskeyBackup>
                )
                val bundle = withContext(Dispatchers.Default) {
                    val catBackup = categoriesList.map {
                        CategoryBackup(it.id, it.name, it.createdAt, it.type)
                    }
                    val pwBackup = passwordsList.map {
                        val plainPw = try {
                            cryptoManager.decrypt(it.encryptedPassword, it.iv)
                        } catch (e: Exception) {
                            throw IllegalStateException("Failed to decrypt password '${it.title}'. Export aborted to prevent data loss.", e)
                        }
                        val plaintextTotp = if (it.encryptedTotpSecret != null && it.totpIv != null) {
                            try {
                                cryptoManager.decrypt(it.encryptedTotpSecret, it.totpIv)
                            } catch (e: Exception) {
                                throw IllegalStateException("Failed to decrypt 2FA secret for '${it.title}'. Export aborted to prevent data loss.", e)
                            }
                        } else null
                        val plaintextNotes = try {
                            cryptoManager.decryptOptional(it.encryptedNotes, it.notesIv, it.notes)
                        } catch (e: Exception) {
                            throw IllegalStateException("Failed to decrypt notes for '${it.title}'. Export aborted to prevent data loss.", e)
                        }
                        val customFieldsBackup = if (it.hasCustomFields) {
                            val cfJson = try {
                                cryptoManager.decryptOptional(it.encryptedCustomFields, it.customFieldsIv)
                            } catch (e: Exception) {
                                throw IllegalStateException("Failed to decrypt custom fields for '${it.title}'. Export aborted to prevent data loss.", e)
                            }
                            EntryFieldCodec.decodeCustomFields(cfJson).map { cf ->
                                CustomFieldBackup(label = cf.label, value = cf.value, type = cf.type.name)
                            }.ifEmpty { null }
                        } else null
                        val extraUrls = it.additionalUrls.ifEmpty { null }
                        PasswordBackup(
                            id = it.id,
                            title = it.title,
                            username = it.username,
                            plaintext = plainPw,
                            url = it.url,
                            notes = plaintextNotes,
                            categoryId = it.categoryId,
                            isFavorite = it.isFavorite,
                            createdAt = it.createdAt,
                            updatedAt = it.updatedAt,
                            plaintextTotp = plaintextTotp,
                            customOrder = it.customOrder,
                            icon = it.icon,
                            excludeFromAudit = it.excludeFromAudit,
                            email = it.email.ifBlank { null },
                            additionalUrls = extraUrls,
                            customFields = customFieldsBackup
                        )
                    }
                    val apiBackup = apiKeysList.map {
                        val plaintext = try {
                            cryptoManager.decrypt(it.encryptedApiKey, it.iv)
                        } catch (e: Exception) {
                            throw IllegalStateException("Failed to decrypt API key '${it.serviceName}'. Export aborted to prevent data loss.", e)
                        }
                        val plaintextNotes = try {
                            cryptoManager.decryptOptional(it.encryptedNotes, it.notesIv, it.notes)
                        } catch (e: Exception) {
                            throw IllegalStateException("Failed to decrypt notes for API key '${it.serviceName}'. Export aborted to prevent data loss.", e)
                        }
                        val customFieldsBackup = if (it.hasCustomFields) {
                            val cfJson = try {
                                cryptoManager.decryptOptional(it.encryptedCustomFields, it.customFieldsIv)
                            } catch (e: Exception) {
                                throw IllegalStateException("Failed to decrypt custom fields for API key '${it.serviceName}'. Export aborted to prevent data loss.", e)
                            }
                            EntryFieldCodec.decodeCustomFields(cfJson).map { cf ->
                                CustomFieldBackup(label = cf.label, value = cf.value, type = cf.type.name)
                            }.ifEmpty { null }
                        } else null
                        ApiKeyBackup(
                            id = it.id,
                            serviceName = it.serviceName,
                            plaintext = plaintext,
                            notes = plaintextNotes,
                            categoryId = it.categoryId,
                            isFavorite = it.isFavorite,
                            createdAt = it.createdAt,
                            updatedAt = it.updatedAt,
                            customOrder = it.customOrder,
                            icon = it.icon,
                            customFields = customFieldsBackup
                        )
                    }
                    val pkBackup = passkeysList.map {
                        val plainKey = try {
                            cryptoManager.decrypt(it.encryptedPrivateKey, it.privateKeyIv)
                        } catch (e: Exception) {
                            throw IllegalStateException("Failed to decrypt passkey '${it.rpId}'. Export aborted to prevent data loss.", e)
                        }
                        PasskeyBackup(
                            credentialId = it.credentialId,
                            rpId = it.rpId,
                            rpName = it.rpName,
                            userHandle = it.userHandle,
                            userName = it.userName,
                            userDisplayName = it.userDisplayName,
                            plaintextPrivateKey = plainKey,
                            publicKeyCose = it.publicKeyCose,
                            signCount = it.signCount,
                            createdAt = it.createdAt,
                            lastUsedAt = it.lastUsedAt
                        )
                    }
                    ExportBundle(catBackup, pwBackup, apiBackup, pkBackup)
                }

                // Step 3: Serialize, PBKDF2-encrypt, and write to file.
                // This is CPU + I/O heavy — run on Dispatchers.IO.
                withContext(Dispatchers.IO) {
                    val settingsBackup = if (includeAppSettings) {
                        val masterMgr = MasterPasswordManager.getInstance(getApplication())
                        AppSettingsBackup(
                            autoLockTimeout = masterMgr.getAutoLockTimeout(),
                            screenSecurityEnabled = masterMgr.isScreenSecurityEnabled(),
                            biometricEnabled = masterMgr.isBiometricEnabled(),
                            passwordSortOption = vaultPrefs.getPasswordSortOption().name,
                            passwordPinFavorites = vaultPrefs.getPasswordPinFavorites(),
                            apiKeySortOption = vaultPrefs.getApiKeySortOption().name,
                            apiKeyPinFavorites = vaultPrefs.getApiKeyPinFavorites(),
                            swipeToDeleteEnabled = vaultPrefs.isSwipeToDeleteEnabled(),
                            autofillSavePromptEnabled = vaultPrefs.isAutofillSavePromptEnabled(),
                            autofillSaveExceptions = vaultPrefs.getAutofillSaveExceptions().sorted(),
                            trustedAutofillAppLinks = vaultPrefs.getTrustedAutofillAppLinks().sorted(),
                            themeMode = vaultPrefs.getThemeMode().name,
                            dynamicColorEnabled = vaultPrefs.isDynamicColorEnabled(),
                            startupSplashEnabled = vaultPrefs.isStartupSplashEnabled(),
                            defaultLandingTab = vaultPrefs.getDefaultLandingTab().name,
                            appIconPreset = vaultPrefs.getAppIconPreset().name
                        )
                    } else null

                    val payload = BackupPayload(
                        version = 9,
                        categories = bundle.categories,
                        passwords = bundle.passwords,
                        apiKeys = bundle.apiKeys,
                        passkeys = bundle.passkeys,
                        appSettings = settingsBackup
                    )
                    val payloadJson = gson.toJson(payload)
                    val encryptedBackup = backupManager.encryptBackup(payloadJson, password)

                    val contentResolver = getApplication<Application>().contentResolver
                    val outStream = try {
                        contentResolver.openOutputStream(uri, "wt")
                    } catch (_: Exception) {
                        contentResolver.openOutputStream(uri)
                    }
                    outStream?.use { outputStream ->
                        OutputStreamWriter(outputStream, Charsets.UTF_8).use { writer ->
                            writer.write(encryptedBackup)
                            writer.flush()
                        }
                    } ?: throw IllegalStateException("Could not open output stream for the selected file.")
                }

                onSuccess()
            } catch (e: Exception) {
                onError(e.message ?: "Unknown error during export")
            }
        }
    }

    fun importBackup(
        uri: Uri,
        password: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                // Step 1: Read the backup file and run PBKDF2 decryption on Dispatchers.IO.
                val payload = withContext(Dispatchers.IO) {
                    val contentResolver = getApplication<Application>().contentResolver
                    val backupJson = contentResolver.openInputStream(uri)?.use { stream ->
                        stream.bufferedReader(Charsets.UTF_8).readText()
                    } ?: throw IllegalStateException("Could not open the selected backup file.")

                    if (backupJson.isBlank()) {
                        throw IllegalArgumentException("Backup file is empty or unreadable.")
                    }

                    val decryptedJson = try {
                        backupManager.decryptBackup(backupJson, password)
                    } catch (e: Exception) {
                        throw IllegalArgumentException("Wrong backup password or corrupted backup file.")
                    }

                    val parsed = try {
                        gson.fromJson(decryptedJson, BackupPayload::class.java)
                    } catch (e: Exception) {
                        throw IllegalArgumentException("Invalid backup file format.")
                    }

                    if (parsed == null || parsed.version == null || parsed.version !in 1..10) {
                        throw IllegalArgumentException("Unsupported or corrupt backup version.")
                    }
                    parsed
                }

                // Step 2: Re-encrypt all plaintext values with the Android Keystore key off the main thread.
                data class EncryptedPwEntry(
                    val enc: String,
                    val iv: String,
                    val totpEnc: String?,
                    val totpIv: String?,
                    val notesEnc: String,
                    val notesIv: String,
                    val cfEnc: String,
                    val cfIv: String,
                    val additionalUrlsJson: String,
                    val backup: PasswordBackup
                )
                data class EncryptedApiEntry(
                    val enc: String,
                    val iv: String,
                    val notesEnc: String,
                    val notesIv: String,
                    val cfEnc: String,
                    val cfIv: String,
                    val backup: ApiKeyBackup
                )
                data class EncryptedPasskeyBackup(val encKey: String, val iv: String, val backup: PasskeyBackup)
                val (encryptedPasswords, encryptedApiKeys, encryptedPasskeys) = withContext(Dispatchers.Default) {
                    val pwList = payload.passwords.orEmpty().map { p ->
                        val (enc, iv) = cryptoManager.encrypt(p.plaintext ?: "")
                        val totpPair = if (!p.plaintextTotp.isNullOrBlank()) {
                            cryptoManager.encrypt(p.plaintextTotp)
                        } else null
                        val (notesEnc, notesIv) = cryptoManager.encryptOptional(p.notes ?: "")
                        val customFields = p.customFields.orEmpty().map { cf ->
                            VaultCustomField(
                                label = cf.label.orEmpty(),
                                value = cf.value.orEmpty(),
                                type = CustomFieldType.fromNameOrDefault(cf.type)
                            )
                        }
                        val (cfEnc, cfIv) = cryptoManager.encryptOptional(EntryFieldCodec.encodeCustomFields(customFields))
                        val extraUrlsJson = EntryFieldCodec.encodeAdditionalUrls(
                            primaryUrl = p.url ?: "",
                            additionalUrls = p.additionalUrls.orEmpty()
                        )
                        EncryptedPwEntry(enc, iv, totpPair?.first, totpPair?.second, notesEnc, notesIv, cfEnc, cfIv, extraUrlsJson, p)
                    }
                    val apiList = payload.apiKeys.orEmpty().map { k ->
                        val (enc, iv) = cryptoManager.encrypt(k.plaintext ?: "")
                        val (notesEnc, notesIv) = cryptoManager.encryptOptional(k.notes ?: "")
                        val customFields = k.customFields.orEmpty().map { cf ->
                            VaultCustomField(
                                label = cf.label.orEmpty(),
                                value = cf.value.orEmpty(),
                                type = CustomFieldType.fromNameOrDefault(cf.type)
                            )
                        }
                        val (cfEnc, cfIv) = cryptoManager.encryptOptional(EntryFieldCodec.encodeCustomFields(customFields))
                        EncryptedApiEntry(enc, iv, notesEnc, notesIv, cfEnc, cfIv, k)
                    }
                    val pkList = payload.passkeys.orEmpty().mapNotNull { pk ->
                        val plainKey = pk.plaintextPrivateKey
                        val credId = pk.credentialId
                        val rpId = pk.rpId
                        if (plainKey.isNullOrBlank() || credId.isNullOrBlank() || rpId.isNullOrBlank()) {
                            null
                        } else {
                            val (enc, iv) = cryptoManager.encrypt(plainKey)
                            EncryptedPasskeyBackup(enc, iv, pk)
                        }
                    }
                    Triple(pwList, apiList, pkList)
                }

                // Step 3: Atomically restore the database using batch insertions.
                clearDecryptionCache()
                db.withTransaction {
                    db.passwordDao().clearTable()
                    db.apiKeyDao().clearTable()
                    db.passkeyDao().clearTable()
                    db.categoryDao().clearTable()

                    // Insert categories and build old-ID → new-ID mappings per type (handling legacy untyped categories)
                    val passwordCategoryIdMap = mutableMapOf<Int, Int>()
                    val apiKeyCategoryIdMap = mutableMapOf<Int, Int>()
                    val apiKeyReferencedCatIds = payload.apiKeys.orEmpty().mapNotNull { it.categoryId }.toSet()
                    val passwordReferencedCatIds = payload.passwords.orEmpty().mapNotNull { it.categoryId }.toSet()

                    for (cat in payload.categories.orEmpty()) {
                        val name = cat.name ?: ""
                        if (name.isEmpty()) continue
                        val createdAt = cat.createdAt ?: System.currentTimeMillis()
                        if (cat.type != null) {
                            val newId = db.categoryDao().insertCategory(
                                Category(name = name, type = cat.type, createdAt = createdAt)
                            ).toInt()
                            cat.id?.let { oldId ->
                                if (cat.type == CategoryType.API_KEY.name) {
                                    apiKeyCategoryIdMap[oldId] = newId
                                } else {
                                    passwordCategoryIdMap[oldId] = newId
                                }
                            }
                        } else {
                            // Legacy pre-v5 backup: infer type(s) from references so API keys keep valid categories
                            val usedByApi = cat.id != null && cat.id in apiKeyReferencedCatIds
                            val usedByPw = cat.id == null || cat.id in passwordReferencedCatIds || !usedByApi
                            if (usedByPw) {
                                val newPwId = db.categoryDao().insertCategory(
                                    Category(name = name, type = CategoryType.PASSWORD.name, createdAt = createdAt)
                                ).toInt()
                                cat.id?.let { passwordCategoryIdMap[it] = newPwId }
                            }
                            if (usedByApi) {
                                val newApiId = db.categoryDao().insertCategory(
                                    Category(name = name, type = CategoryType.API_KEY.name, createdAt = createdAt)
                                ).toInt()
                                cat.id?.let { apiKeyCategoryIdMap[it] = newApiId }
                            }
                        }
                    }

                    // Batch insert passwords
                    val passwordsToInsert = encryptedPasswords.map { entry ->
                        PasswordEntry(
                            title = entry.backup.title ?: "",
                            username = entry.backup.username ?: "",
                            encryptedPassword = entry.enc,
                            iv = entry.iv,
                            url = entry.backup.url ?: "",
                            notes = "",
                            categoryId = entry.backup.categoryId?.let { passwordCategoryIdMap[it] },
                            isFavorite = entry.backup.isFavorite ?: false,
                            createdAt = entry.backup.createdAt ?: System.currentTimeMillis(),
                            updatedAt = entry.backup.updatedAt ?: System.currentTimeMillis(),
                            encryptedTotpSecret = entry.totpEnc,
                            totpIv = entry.totpIv,
                            customOrder = entry.backup.customOrder ?: 0,
                            icon = entry.backup.icon,
                            excludeFromAudit = entry.backup.excludeFromAudit ?: false,
                            encryptedNotes = entry.notesEnc,
                            notesIv = entry.notesIv,
                            email = entry.backup.email?.trim().orEmpty(),
                            additionalUrlsJson = entry.additionalUrlsJson,
                            encryptedCustomFields = entry.cfEnc,
                            customFieldsIv = entry.cfIv
                        )
                    }
                    passwordDao.insertPasswords(passwordsToInsert)

                    // Batch insert API keys
                    val apiKeysToInsert = encryptedApiKeys.map { entry ->
                        ApiKeyEntry(
                            serviceName = entry.backup.serviceName ?: "",
                            encryptedApiKey = entry.enc,
                            iv = entry.iv,
                            notes = "",
                            categoryId = entry.backup.categoryId?.let { apiKeyCategoryIdMap[it] },
                            isFavorite = entry.backup.isFavorite ?: false,
                            createdAt = entry.backup.createdAt ?: System.currentTimeMillis(),
                            updatedAt = entry.backup.updatedAt ?: System.currentTimeMillis(),
                            customOrder = entry.backup.customOrder ?: 0,
                            icon = entry.backup.icon,
                            encryptedNotes = entry.notesEnc,
                            notesIv = entry.notesIv,
                            encryptedCustomFields = entry.cfEnc,
                            customFieldsIv = entry.cfIv
                        )
                    }
                    db.apiKeyDao().insertApiKeys(apiKeysToInsert)

                    // Batch insert Passkeys
                    if (encryptedPasskeys.isNotEmpty()) {
                        val now = System.currentTimeMillis()
                        val passkeysToInsert = encryptedPasskeys.map { (encKey, iv, pk) ->
                            PasskeyEntry(
                                credentialId = pk.credentialId ?: "",
                                rpId = pk.rpId ?: "",
                                rpName = pk.rpName ?: (pk.rpId ?: ""),
                                userHandle = pk.userHandle ?: "",
                                userName = pk.userName ?: "",
                                userDisplayName = pk.userDisplayName ?: "",
                                encryptedPrivateKey = encKey,
                                privateKeyIv = iv,
                                publicKeyCose = pk.publicKeyCose ?: "",
                                signCount = pk.signCount ?: 0L,
                                createdAt = pk.createdAt ?: now,
                                lastUsedAt = pk.lastUsedAt ?: now
                            )
                        }
                        db.passkeyDao().insertPasskeys(passkeysToInsert)
                    }
                }

                // Restore backed-up app settings if present (Backup v8+)
                payload.appSettings?.let { settings ->
                    val app = getApplication<Application>()
                    val masterMgr = MasterPasswordManager.getInstance(app)
                    val validTimeouts = setOf(-1, 0, 1, 5, 10)
                    settings.autoLockTimeout?.takeIf { it in validTimeouts }?.let {
                        masterMgr.setAutoLockTimeout(it)
                    }
                    settings.screenSecurityEnabled?.let { masterMgr.setScreenSecurityEnabled(it) }
                    settings.biometricEnabled?.let { wantBio ->
                        val canBio = BiometricHelper().canAuthenticate(app)
                        masterMgr.setBiometricEnabled(wantBio && canBio)
                    }
                    settings.passwordSortOption?.let { sortName ->
                        runCatching { SortOption.valueOf(sortName) }.getOrNull()?.let {
                            vaultPrefs.setPasswordSortOption(it)
                        }
                    }
                    settings.passwordPinFavorites?.let { vaultPrefs.setPasswordPinFavorites(it) }
                    settings.apiKeySortOption?.let { sortName ->
                        runCatching { SortOption.valueOf(sortName) }.getOrNull()?.let {
                            vaultPrefs.setApiKeySortOption(it)
                        }
                    }
                    settings.apiKeyPinFavorites?.let { vaultPrefs.setApiKeyPinFavorites(it) }
                    settings.swipeToDeleteEnabled?.let { vaultPrefs.setSwipeToDeleteEnabled(it) }
                    settings.autofillSavePromptEnabled?.let { vaultPrefs.setAutofillSavePromptEnabled(it) }
                    settings.autofillSaveExceptions?.let { vaultPrefs.setAutofillSaveExceptions(it.toSet()) }
                    settings.trustedAutofillAppLinks?.let { vaultPrefs.setTrustedAutofillAppLinks(it.toSet()) }
                    settings.themeMode?.let { modeName ->
                        runCatching { com.aipos.aipospm.data.AppThemeMode.valueOf(modeName) }.getOrNull()?.let {
                            vaultPrefs.setThemeMode(it)
                            com.aipos.aipospm.security.WindowSecurityHelper.applySystemNightMode(getApplication(), it)
                        }
                    }
                    settings.dynamicColorEnabled?.let { vaultPrefs.setDynamicColorEnabled(it) }
                    settings.startupSplashEnabled?.let { vaultPrefs.setStartupSplashEnabled(it) }
                    settings.defaultLandingTab?.let { tabName ->
                        vaultPrefs.setDefaultLandingTab(DefaultLandingTab.fromNameOrDefault(tabName))
                    }
                    settings.appIconPreset?.let { presetName ->
                        val preset = AppIconPreset.fromNameOrDefault(presetName)
                        vaultPrefs.setAppIconPreset(preset)
                        AppIconManager.applyPreset(app, preset)
                    }
                    refreshPreferencesFromStorage()
                }

                clearDecryptionCache()
                onSuccess()
            } catch (e: Exception) {
                onError(e.message ?: "Failed to decrypt or restore backup")
            }
        }
    }

    /**
     * Rolls back restored database rows if first-launch Master Password initialization fails,
     * ensuring restored credentials never remain in storage without a Master Password.
     */
    fun wipeVaultOnAbortedRestore() {
        viewModelScope.launch(Dispatchers.IO) {
            clearDecryptionCache()
            runCatching {
                db.withTransaction {
                    db.passwordDao().clearTable()
                    db.apiKeyDao().clearTable()
                    db.passkeyDao().clearTable()
                    db.categoryDao().clearTable()
                }
            }
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return try {
            getApplication<Application>().contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Unified third-party vault importer supporting:
     * - Direct encrypted KeePass `.kdbx` databases (#30)
     * - AliasVault `.avux` archives, FIDO CXF `.json`, and `.csv` exports (#34)
     * - Bitwarden unencrypted `.json` (credentials + passkeys)
     * - Bitwarden, KeePass, and 1Password `.csv` exports
     */
    fun importVaultFile(
        uri: Uri,
        onResult: (VaultImportResult) -> Unit
    ) {
        viewModelScope.launch {
            try {
                var resolvedFileName: String? = null
                val parseResult = withContext(Dispatchers.IO) {
                    val contentResolver = getApplication<Application>().contentResolver
                    resolvedFileName = resolveDisplayName(uri)
                    contentResolver.openInputStream(uri)?.use { stream ->
                        VaultImportParser.parseBundle(stream, resolvedFileName)
                    } ?: Result.failure(IllegalStateException("Could not open the selected file."))
                }

                val bundle = parseResult.getOrElse { throwable ->
                    when (throwable) {
                        is KdbxCredentialsRequiredException -> {
                            onResult(VaultImportResult.NeedsKdbxCredentials(uri, resolvedFileName))
                        }
                        is EncryptedVaultException -> {
                            onResult(
                                VaultImportResult.EncryptedExport(
                                    throwable.message ?: "Encrypted exports cannot be imported without first exporting unencrypted."
                                )
                            )
                        }
                        else -> {
                            onResult(
                                VaultImportResult.Error(
                                    throwable.message ?: "Failed to parse the selected vault file."
                                )
                            )
                        }
                    }
                    return@launch
                }

                persistImportedBundle(bundle, onResult)
            } catch (e: Exception) {
                onResult(VaultImportResult.Error(e.message ?: "Failed to import vault file"))
            }
        }
    }

    /**
     * Decrypts and imports an encrypted KeePass `.kdbx` database off the main thread (#30).
     * Password and key-file buffers are zeroed immediately after decryption.
     */
    fun importKdbxFile(
        uri: Uri,
        passwordChars: CharArray?,
        keyFileUri: Uri?,
        onResult: (VaultImportResult) -> Unit
    ) {
        viewModelScope.launch {
            var kdbxBytes: ByteArray? = null
            var keyFileBytes: ByteArray? = null
            try {
                val contentResolver = getApplication<Application>().contentResolver
                val readError = withContext(Dispatchers.IO) {
                    try {
                        kdbxBytes = contentResolver.openInputStream(uri)?.use { stream ->
                            VaultImportParser.readBoundedBytes(stream, KdbxHeaderSafetyValidator.MAX_KDBX_FILE_BYTES)
                        } ?: return@withContext "Could not open the selected .kdbx file."

                        if (keyFileUri != null) {
                            keyFileBytes = contentResolver.openInputStream(keyFileUri)?.use { stream ->
                                VaultImportParser.readBoundedBytes(stream, 1024 * 1024) // 1 MiB key-file cap
                            } ?: return@withContext "Could not read the selected KeePass key file."
                        }
                        null
                    } catch (e: Exception) {
                        e.message ?: "Failed to read KeePass database files."
                    }
                }

                if (readError != null) {
                    passwordChars?.fill('\u0000')
                    keyFileBytes?.fill(0)
                    onResult(VaultImportResult.Error(readError))
                    return@launch
                }

                val importResult = withContext(Dispatchers.Default) {
                    KdbxVaultImporter.import(
                        kdbxBytes = kdbxBytes!!,
                        passwordChars = passwordChars,
                        keyFileBytes = keyFileBytes
                    )
                }

                val bundle = importResult.getOrElse { throwable ->
                    onResult(VaultImportResult.Error(throwable.message ?: "Failed to decrypt KeePass database."))
                    return@launch
                }

                persistImportedBundle(bundle, onResult)
            } catch (e: Exception) {
                passwordChars?.fill('\u0000')
                keyFileBytes?.fill(0)
                onResult(VaultImportResult.Error(e.message ?: "Failed to import KeePass database."))
            } finally {
                kdbxBytes?.fill(0)
            }
        }
    }

    private suspend fun persistImportedBundle(
        bundle: VaultImportBundle,
        onResult: (VaultImportResult) -> Unit
    ) {
        if (bundle.isEmpty) {
            val emptyMsg = if (bundle.skippedPasskeys > 0) {
                "No compatible credentials or ES256 passkeys were found (${bundle.skippedPasskeys} unsupported passkey(s) skipped)."
            } else {
                "No credentials or passkeys could be imported. Please verify that the file is a valid KeePass (.kdbx), AliasVault (.avux/.json/.csv), Bitwarden, or CSV export."
            }
            onResult(VaultImportResult.Empty(emptyMsg))
            return
        }

        val importEntries = bundle.entries
        val importPasskeys = bundle.passkeys

        data class EncryptedImportEntry(
            val title: String,
            val username: String,
            val email: String,
            val encPw: String,
            val iv: String,
            val url: String,
            val additionalUrlsJson: String,
            val encNotes: String,
            val notesIv: String,
            val encCustomFields: String,
            val customFieldsIv: String,
            val categoryName: String?,
            val isFavorite: Boolean,
            val encTotp: String?,
            val totpIv: String?
        )

        val encryptedEntries = withContext(Dispatchers.Default) {
            importEntries.map { entry ->
                val (encPw, iv) = cryptoManager.encrypt(entry.password)
                val totpPair = if (!entry.totpSecret.isNullOrBlank()) {
                    cryptoManager.encrypt(entry.totpSecret)
                } else null
                val (encNotes, notesIv) = cryptoManager.encryptOptional(entry.notes)
                val encodedCustomFields = EntryFieldCodec.encodeCustomFields(entry.customFields)
                val (encCf, cfIv) = cryptoManager.encryptOptional(encodedCustomFields)
                val additionalUrlsJson = EntryFieldCodec.encodeAdditionalUrls(entry.url, entry.additionalUrls)
                EncryptedImportEntry(
                    title = entry.title,
                    username = entry.username,
                    email = entry.email.trim(),
                    encPw = encPw,
                    iv = iv,
                    url = entry.url.trim(),
                    additionalUrlsJson = additionalUrlsJson,
                    encNotes = encNotes,
                    notesIv = notesIv,
                    encCustomFields = encCf,
                    customFieldsIv = cfIv,
                    categoryName = entry.categoryName,
                    isFavorite = entry.isFavorite,
                    encTotp = totpPair?.first,
                    totpIv = totpPair?.second
                )
            }
        }

        val encryptedPasskeys = withContext(Dispatchers.Default) {
            importPasskeys.map { pk ->
                val (encKey, keyIv) = cryptoManager.encrypt(pk.pkcs8PrivateKeyBase64Url)
                PasskeyEntry(
                    credentialId = pk.credentialId,
                    rpId = pk.rpId,
                    rpName = pk.rpName,
                    userHandle = pk.userHandle,
                    userName = pk.userName,
                    userDisplayName = pk.userDisplayName,
                    encryptedPrivateKey = encKey,
                    privateKeyIv = keyIv,
                    publicKeyCose = pk.publicKeyCose,
                    signCount = pk.signCount,
                    createdAt = pk.createdAt,
                    lastUsedAt = pk.createdAt
                )
            }
        }

        var insertedPasskeysCount = 0
        var duplicatePasskeysCount = 0
        db.withTransaction {
            if (encryptedEntries.isNotEmpty()) {
                val existingCategories = db.categoryDao().getCategoriesByTypeSync(CategoryType.PASSWORD.name)
                val categoryCache = existingCategories.associateBy { it.name.lowercase() }.toMutableMap()

                val passwordsToInsert = mutableListOf<PasswordEntry>()

                for (entry in encryptedEntries) {
                    var categoryId: Int? = null
                    val catName = entry.categoryName?.trim()
                    if (!catName.isNullOrEmpty()) {
                        val cachedCat = categoryCache[catName.lowercase()]
                        if (cachedCat != null) {
                            categoryId = cachedCat.id
                        } else {
                            val newCatId = db.categoryDao().insertCategory(
                                Category(name = catName, type = CategoryType.PASSWORD.name)
                            ).toInt()
                            val newCat = Category(id = newCatId, name = catName, type = CategoryType.PASSWORD.name)
                            categoryCache[catName.lowercase()] = newCat
                            categoryId = newCatId
                        }
                    }

                    passwordsToInsert.add(
                        PasswordEntry(
                            title = entry.title,
                            username = entry.username,
                            encryptedPassword = entry.encPw,
                            iv = entry.iv,
                            url = entry.url,
                            notes = "",
                            categoryId = categoryId,
                            isFavorite = entry.isFavorite,
                            encryptedTotpSecret = entry.encTotp,
                            totpIv = entry.totpIv,
                            encryptedNotes = entry.encNotes,
                            notesIv = entry.notesIv,
                            email = entry.email,
                            additionalUrlsJson = entry.additionalUrlsJson,
                            encryptedCustomFields = entry.encCustomFields,
                            customFieldsIv = entry.customFieldsIv
                        )
                    )
                }

                passwordDao.insertPasswords(passwordsToInsert)
            }

            if (encryptedPasskeys.isNotEmpty()) {
                val passkeyDao = db.passkeyDao()
                val existingIds = passkeyDao.getActivePasskeysList()
                    .mapTo(HashSet()) { it.credentialId }
                val newPasskeys = mutableListOf<PasskeyEntry>()
                for (pk in encryptedPasskeys) {
                    if (existingIds.add(pk.credentialId)) {
                        newPasskeys.add(pk)
                    } else {
                        duplicatePasskeysCount++
                    }
                }
                if (newPasskeys.isNotEmpty()) {
                    passkeyDao.insertPasskeys(newPasskeys)
                    insertedPasskeysCount = newPasskeys.size
                }
            }
        }

        clearDecryptionCache()
        onResult(
            VaultImportResult.Success(
                count = importEntries.size,
                passkeyCount = insertedPasskeysCount,
                skippedPasskeyCount = duplicatePasskeysCount,
                unsupportedPasskeyCount = bundle.skippedPasskeys,
                isEncryptedSource = bundle.isEncryptedSource
            )
        )
    }

    /**
     * Generates an offline, print-ready A4 PDF emergency sheet via Android's built-in PdfDocument (#31)
     * and writes it directly to the SAF destination URI opened in truncation (`"wt"`) mode.
     */
    fun exportEmergencyPdf(
        uri: Uri,
        options: PdfExportOptions,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (!options.hasAnyContentSelected) {
            onError("Select at least one vault section to include in the PDF.")
            return
        }
        viewModelScope.launch {
            try {
                val sheetData = withContext(Dispatchers.IO) {
                    val categoriesById = db.categoryDao().getAllCategoriesSync().associateBy { it.id }

                    val passwords = if (options.includePasswords) {
                        passwordDao.getActivePasswordsList()
                            .sortedWith(
                                compareBy<PasswordEntry>(
                                    { categoriesById[it.categoryId]?.name?.lowercase() ?: "\uFFFF" },
                                    { it.title.lowercase() }
                                )
                            )
                            .map { entry ->
                                val pw = runCatching { cryptoManager.decrypt(entry.encryptedPassword, entry.iv) }
                                    .getOrDefault("*** Decryption failed ***")
                                val notes = if (options.includeNotes) {
                                    runCatching {
                                        cryptoManager.decryptOptional(entry.encryptedNotes, entry.notesIv, entry.notes)
                                    }.getOrDefault("")
                                } else ""
                                val totp = if (options.includeTotpSecrets &&
                                    !entry.encryptedTotpSecret.isNullOrBlank() &&
                                    !entry.totpIv.isNullOrBlank()
                                ) {
                                    runCatching {
                                        cryptoManager.decrypt(entry.encryptedTotpSecret, entry.totpIv)
                                    }.getOrNull()
                                } else null
                                val customFields = if (options.includeCustomFields && entry.hasCustomFields) {
                                    runCatching {
                                        EntryFieldCodec.decodeCustomFields(
                                            cryptoManager.decryptOptional(entry.encryptedCustomFields, entry.customFieldsIv)
                                        )
                                    }.getOrDefault(emptyList())
                                } else emptyList()
                                PdfPasswordItem(
                                    title = entry.title,
                                    categoryName = entry.categoryId?.let { categoriesById[it]?.name },
                                    username = entry.username,
                                    password = pw,
                                    url = entry.url,
                                    notes = notes,
                                    totpSecret = totp,
                                    email = entry.email,
                                    additionalUrls = entry.additionalUrls,
                                    customFields = customFields
                                )
                            }
                    } else emptyList()

                    val apiKeys = if (options.includeApiKeys) {
                        db.apiKeyDao().getActiveApiKeysList()
                            .sortedWith(
                                compareBy<ApiKeyEntry>(
                                    { categoriesById[it.categoryId]?.name?.lowercase() ?: "\uFFFF" },
                                    { it.serviceName.lowercase() }
                                )
                            )
                            .map { entry ->
                                val secretKey = runCatching { cryptoManager.decrypt(entry.encryptedApiKey, entry.iv) }
                                    .getOrDefault("*** Decryption failed ***")
                                val notes = if (options.includeNotes) {
                                    runCatching {
                                        cryptoManager.decryptOptional(entry.encryptedNotes, entry.notesIv, entry.notes)
                                    }.getOrDefault("")
                                } else ""
                                val customFields = if (options.includeCustomFields && entry.hasCustomFields) {
                                    runCatching {
                                        EntryFieldCodec.decodeCustomFields(
                                            cryptoManager.decryptOptional(entry.encryptedCustomFields, entry.customFieldsIv)
                                        )
                                    }.getOrDefault(emptyList())
                                } else emptyList()
                                PdfApiKeyItem(
                                    title = entry.serviceName,
                                    service = "",
                                    categoryName = entry.categoryId?.let { categoriesById[it]?.name },
                                    apiKey = secretKey,
                                    notes = notes,
                                    customFields = customFields
                                )
                            }
                    } else emptyList()

                    val passkeys = if (options.includePasskeySummary) {
                        db.passkeyDao().getActivePasskeysList()
                            .sortedBy { it.rpId.lowercase() }
                            .map { pk ->
                                PdfPasskeySummaryItem(
                                    rpId = pk.rpId,
                                    rpName = pk.rpName,
                                    userName = pk.userName,
                                    userDisplayName = pk.userDisplayName,
                                    createdAt = pk.createdAt
                                )
                            }
                    } else emptyList()

                    PdfEmergencySheetData(
                        generatedAtMillis = System.currentTimeMillis(),
                        passwords = passwords,
                        apiKeys = apiKeys,
                        passkeys = passkeys
                    )
                }

                withContext(Dispatchers.IO) {
                    val out = getApplication<Application>().contentResolver.openOutputStream(uri, "wt")
                        ?: throw IllegalStateException("Could not open destination file for PDF export.")
                    out.use { stream ->
                        EmergencyPdfExporter.exportToPdf(sheetData, options, stream)
                    }
                }
                onSuccess()
            } catch (e: Exception) {
                onError(e.message ?: "Failed to generate printable PDF backup.")
            }
        }
    }

    private suspend fun collectPortableVaultRecords(
        includeApiKeys: Boolean
    ): Pair<List<PortablePasswordRecord>, List<PortableApiKeyRecord>> = withContext(Dispatchers.IO) {
        val categoriesById = db.categoryDao().getAllCategoriesSync().associateBy { it.id }

        val passwords = passwordDao.getActivePasswordsList()
            .sortedWith(
                compareBy<PasswordEntry>(
                    { categoriesById[it.categoryId]?.name?.lowercase() ?: "\uFFFF" },
                    { it.title.lowercase() }
                )
            )
            .map { entry ->
                val pw = cryptoManager.decrypt(entry.encryptedPassword, entry.iv)
                val notes = cryptoManager.decryptOptional(entry.encryptedNotes, entry.notesIv, entry.notes)
                val totp = if (!entry.encryptedTotpSecret.isNullOrBlank() && !entry.totpIv.isNullOrBlank()) {
                    cryptoManager.decrypt(entry.encryptedTotpSecret, entry.totpIv)
                } else {
                    null
                }
                val customFields = if (entry.hasCustomFields) {
                    EntryFieldCodec.decodeCustomFields(
                        cryptoManager.decryptOptional(entry.encryptedCustomFields, entry.customFieldsIv)
                    )
                } else emptyList()
                PortablePasswordRecord(
                    title = entry.title,
                    categoryName = entry.categoryId?.let { categoriesById[it]?.name },
                    username = entry.username,
                    password = pw,
                    url = entry.url,
                    notes = notes,
                    isFavorite = entry.isFavorite,
                    totpSecret = totp,
                    email = entry.email,
                    additionalUrls = entry.additionalUrls,
                    customFields = customFields
                )
            }

        val apiKeys = if (includeApiKeys) {
            db.apiKeyDao().getActiveApiKeysList()
                .sortedWith(
                    compareBy<ApiKeyEntry>(
                        { categoriesById[it.categoryId]?.name?.lowercase() ?: "\uFFFF" },
                        { it.serviceName.lowercase() }
                    )
                )
                .map { entry ->
                    val secretKey = cryptoManager.decrypt(entry.encryptedApiKey, entry.iv)
                    val notes = cryptoManager.decryptOptional(entry.encryptedNotes, entry.notesIv, entry.notes)
                    val customFields = if (entry.hasCustomFields) {
                        EntryFieldCodec.decodeCustomFields(
                            cryptoManager.decryptOptional(entry.encryptedCustomFields, entry.customFieldsIv)
                        )
                    } else emptyList()
                    PortableApiKeyRecord(
                        title = entry.serviceName,
                        categoryName = entry.categoryId?.let { categoriesById[it]?.name },
                        apiKey = secretKey,
                        notes = notes,
                        isFavorite = entry.isFavorite,
                        customFields = customFields
                    )
                }
        } else {
            emptyList()
        }

        passwords to apiKeys
    }

    /**
     * Exports active vault credentials (and optional API keys) into a portable encrypted
     * KeePass 4.0 (`.kdbx`, Argon2id) database written via SAF truncation mode (#42).
     * Always zeroes [passwordChars] before returning.
     */
    fun exportVaultAsKdbx(
        uri: Uri,
        passwordChars: CharArray,
        includeApiKeys: Boolean,
        onSuccess: (exportedCount: Int) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val (passwords, apiKeys) = collectPortableVaultRecords(includeApiKeys = includeApiKeys)
                if (passwords.isEmpty() && apiKeys.isEmpty()) {
                    throw IllegalArgumentException("Your vault has no entries to export.")
                }

                val (kdbxBytes, exportedCount) = withContext(Dispatchers.Default) {
                    val buffer = ByteArrayOutputStream()
                    val count = KdbxVaultExporter.export(
                        passwords = passwords,
                        apiKeys = apiKeys,
                        passwordChars = passwordChars,
                        outputStream = buffer
                    ).getOrThrow()
                    buffer.toByteArray() to count
                }

                withContext(Dispatchers.IO) {
                    val contentResolver = getApplication<Application>().contentResolver
                    val outStream = try {
                        contentResolver.openOutputStream(uri, "wt")
                    } catch (_: Exception) {
                        contentResolver.openOutputStream(uri)
                    } ?: throw IllegalStateException("Could not open destination file for KeePass export.")
                    outStream.use { stream ->
                        stream.write(kdbxBytes)
                        stream.flush()
                    }
                }
                onSuccess(exportedCount)
            } catch (e: Exception) {
                onError(e.message ?: "Failed to export KeePass (.kdbx) database.")
            } finally {
                passwordChars.fill('\u0000')
            }
        }
    }

    /**
     * Exports active vault credentials (and optional API keys) into an unencrypted RFC 4180
     * Bitwarden-compatible CSV file written via SAF truncation mode (#42).
     */
    fun exportVaultAsCsv(
        uri: Uri,
        includeApiKeys: Boolean,
        onSuccess: (exportedCount: Int) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val (passwords, apiKeys) = collectPortableVaultRecords(includeApiKeys = includeApiKeys)
                val totalCount = passwords.size + apiKeys.size
                if (totalCount == 0) {
                    throw IllegalArgumentException("Your vault has no entries to export.")
                }

                val csvContent = withContext(Dispatchers.Default) {
                    CsvVaultExporter.exportToString(
                        passwords = passwords,
                        apiKeys = apiKeys
                    )
                }

                withContext(Dispatchers.IO) {
                    val contentResolver = getApplication<Application>().contentResolver
                    val outStream = try {
                        contentResolver.openOutputStream(uri, "wt")
                    } catch (_: Exception) {
                        contentResolver.openOutputStream(uri)
                    } ?: throw IllegalStateException("Could not open destination file for CSV export.")
                    outStream.use { stream ->
                        OutputStreamWriter(stream, Charsets.UTF_8).use { writer ->
                            writer.write(csvContent)
                            writer.flush()
                        }
                    }
                }
                onSuccess(totalCount)
            } catch (e: Exception) {
                onError(e.message ?: "Failed to export CSV file.")
            }
        }
    }

    fun importCsv(
        uri: Uri,
        onSuccess: (insertedCount: Int) -> Unit,
        onError: (String) -> Unit
    ) {
        importVaultFile(uri) { result ->
            when (result) {
                is VaultImportResult.Success -> onSuccess(result.count)
                is VaultImportResult.NeedsKdbxCredentials -> onError("Encrypted KeePass (.kdbx) files require password/key-file unlock.")
                is VaultImportResult.EncryptedExport -> onError(result.message)
                is VaultImportResult.Empty -> onError(result.message)
                is VaultImportResult.Error -> onError(result.message)
            }
        }
    }

    private var loadJob: kotlinx.coroutines.Job? = null

    fun loadPassword(id: Int) {
        loadJob?.cancel()
        _uiState.value = _uiState.value.copy(isLoading = true)
        loadJob = viewModelScope.launch {
            passwordDao.getPasswordById(id).collect { entry ->
                if (entry != null) {
                    data class DecryptedEntryPayload(
                        val password: String,
                        val totp: String,
                        val notes: String,
                        val customFields: List<VaultCustomField>
                    )
                    val decryptedPayload = withContext(Dispatchers.Default) {
                        val pw = decryptPassword(entry)
                        val totp = if (entry.encryptedTotpSecret != null && entry.totpIv != null) {
                            try {
                                cryptoManager.decrypt(entry.encryptedTotpSecret, entry.totpIv)
                            } catch (_: Exception) { "" }
                        } else ""
                        val notes = try {
                            cryptoManager.decryptOptional(entry.encryptedNotes, entry.notesIv, entry.notes)
                        } catch (_: Exception) { "*** Decryption failed ***" }
                        val customFields = if (entry.hasCustomFields) {
                            try {
                                EntryFieldCodec.decodeCustomFields(
                                    cryptoManager.decryptOptional(entry.encryptedCustomFields, entry.customFieldsIv)
                                )
                            } catch (_: Exception) { emptyList() }
                        } else emptyList()
                        DecryptedEntryPayload(pw, totp, notes, customFields)
                    }
                    _uiState.value = _uiState.value.copy(
                        selectedPassword = entry,
                        decryptedPassword = decryptedPayload.password,
                        decryptedTotpSecret = decryptedPayload.totp,
                        decryptedNotes = decryptedPayload.notes,
                        decryptedCustomFields = decryptedPayload.customFields,
                        isLoading = false
                    )
                } else {
                    _uiState.value = _uiState.value.copy(
                        selectedPassword = null,
                        decryptedPassword = "",
                        decryptedTotpSecret = "",
                        decryptedNotes = "",
                        decryptedCustomFields = emptyList(),
                        isLoading = false
                    )
                }
            }
        }
    }

    fun restorePassword(entry: PasswordEntry) {
        restorePasswordById(entry.id)
    }

    fun restorePasswordById(id: Int) {
        viewModelScope.launch {
            try {
                passwordDao.restorePasswordById(id)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = "Failed to restore: ${e.message}")
            }
        }
    }

    fun decryptPassword(entry: PasswordEntry): String {
        return try {
            cryptoManager.decrypt(entry.encryptedPassword, entry.iv)
        } catch (e: Exception) {
            "*** Decryption failed ***"
        }
    }

    fun deletePassword(entry: PasswordEntry) {
        deletePasswordById(entry.id)
    }

    fun deletePasswordById(id: Int) {
        viewModelScope.launch {
            try {
                passwordDao.softDeletePassword(id)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = "Failed to delete: ${e.message}")
            }
        }
    }

    fun permanentlyDeletePassword(id: Int) {
        viewModelScope.launch {
            try {
                passwordDao.permanentlyDeletePassword(id)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = "Failed to permanently delete: ${e.message}")
            }
        }
    }

    fun emptyTrash() {
        viewModelScope.launch {
            try {
                passwordDao.emptyPasswordTrash()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = "Failed to empty trash: ${e.message}")
            }
        }
    }

    fun toggleFavorite(entry: PasswordEntry) {
        viewModelScope.launch {
            passwordDao.updatePassword(entry.copy(isFavorite = !entry.isFavorite))
        }
    }

    fun setExcludeFromAudit(entry: PasswordEntry, exclude: Boolean) {
        viewModelScope.launch {
            passwordDao.updatePassword(entry.copy(excludeFromAudit = exclude))
        }
    }

    /**
     * Encrypts and updates only the notes field for an existing password entry without
     * setting [PasswordUiState.saveSuccess], allowing in-place full-screen editing from
     * PasswordDetailScreen without navigating away or losing scroll position (#28).
     */
    fun updatePasswordNotes(
        entry: PasswordEntry,
        newNotes: String,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                val cleaned = newNotes.trim()
                val (encNotes, notesIv) = withContext(Dispatchers.Default) {
                    cryptoManager.encryptOptional(cleaned)
                }
                val updated = entry.copy(
                    notes = "",
                    encryptedNotes = encNotes,
                    notesIv = notesIv,
                    updatedAt = System.currentTimeMillis()
                )
                passwordDao.updatePassword(updated)
                onComplete(true)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = "Failed to save notes: ${e.message}")
                onComplete(false)
            }
        }
    }

    fun resetSaveSuccess() {
        _uiState.value = _uiState.value.copy(saveSuccess = false)
    }

    fun clearSelection() {
        loadJob?.cancel()
        loadJob = null
        _uiState.value = PasswordUiState()
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }
}
