package com.drift.stream.presentation.addons

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drift.stream.data.remote.addon.AddonUrlBuilder
import com.drift.stream.domain.model.Addon
import com.drift.stream.domain.model.AddonOwner
import com.drift.stream.domain.model.CINEMETA_URL
import com.drift.stream.domain.model.Outcome
import com.drift.stream.domain.model.capabilities
import com.drift.stream.domain.model.isUsable
import com.drift.stream.domain.repository.AddonRepository
import com.drift.stream.domain.repository.ContentPrefsRepository
import com.drift.stream.domain.usecase.EnsureDefaultAddons
import com.drift.stream.domain.usecase.RefreshAllAddons
import com.drift.stream.domain.usecase.toDisplayHost
import com.drift.stream.resources.Res
import com.drift.stream.resources.addon_copied_clipboard
import com.drift.stream.resources.addon_installed_success
import com.drift.stream.resources.addon_refresh_all_partial
import com.drift.stream.resources.addon_refresh_all_success
import com.drift.stream.resources.addon_removed_success
import com.drift.stream.resources.addon_updated_name_success
import com.drift.stream.resources.addon_updated_success
import com.drift.stream.resources.error_addon_invalid_url
import com.drift.stream.resources.error_addon_network
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AddonManagerViewModel(
    private val addonRepository: AddonRepository,
    private val ensureDefaultAddons: EnsureDefaultAddons,
    private val contentPrefsRepository: ContentPrefsRepository,
    private val refreshAllAddons: RefreshAllAddons,
) : ViewModel() {
    private val _uiState = MutableStateFlow(AddonManagerUiState())
    val uiState: StateFlow<AddonManagerUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<AddonManagerEffect>()
    val effects: SharedFlow<AddonManagerEffect> = _effects.asSharedFlow()

    private var checkJob: Job? = null
    private var installJob: Job? = null

    init {
        viewModelScope.launch {
            combine(
                addonRepository.observeAll(),
                contentPrefsRepository.familyMode,
            ) { list, familyMode ->
                val own = list.filter { it.owner is AddonOwner.Own }
                _uiState.update { current ->
                    current.copy(
                        addons = own,
                        capabilities = own.filter { it.enabled && (!familyMode || !it.isAdult) }.capabilities(),
                        isFamilyMode = familyMode,
                    )
                }
            }.collect {}
        }
        runSeed()
    }

    fun onEvent(event: AddonManagerEvent) {
        when (event) {
            is AddonManagerEvent.OpenAdd,
            is AddonManagerEvent.UrlChanged,
            AddonManagerEvent.Check,
            AddonManagerEvent.Install,
            AddonManagerEvent.DismissAddSheet,
            -> {
                handleAddSheetEvent(event)
            }

            is AddonManagerEvent.SearchQueryChanged -> {
                _uiState.update { it.copy(searchQuery = event.query) }
            }

            AddonManagerEvent.ClearSearch -> {
                _uiState.update { it.copy(searchQuery = "") }
            }

            is AddonManagerEvent.SelectCategory -> {
                _uiState.update { it.copy(selectedCategory = event.category) }
            }

            is AddonManagerEvent.MoveUp,
            is AddonManagerEvent.MoveDown,
            -> {
                handleMove(event)
            }

            is AddonManagerEvent.RequestRemove -> {
                _uiState.update { it.copy(removeTarget = event.addon) }
            }

            AddonManagerEvent.CancelRemove -> {
                _uiState.update { it.copy(removeTarget = null) }
            }

            AddonManagerEvent.ConfirmRemove -> {
                confirmRemove()
            }

            else -> {
                handleListEvent(event)
            }
        }
    }

    private fun handleAddSheetEvent(event: AddonManagerEvent) {
        when (event) {
            is AddonManagerEvent.OpenAdd -> {
                val url = event.prefill?.trim().orEmpty()
                _uiState.update { it.copy(addSheetState = AddSheetState.Input(url = url)) }
                if (event.autoCheck && url.isNotEmpty()) {
                    checkAddonUrl()
                }
            }

            is AddonManagerEvent.UrlChanged -> {
                _uiState.update { it.copy(addSheetState = AddSheetState.Input(url = event.url)) }
            }

            AddonManagerEvent.Check -> {
                checkAddonUrl()
            }

            AddonManagerEvent.Install -> {
                installAddon()
            }

            AddonManagerEvent.DismissAddSheet -> {
                checkJob?.cancel()
                checkJob = null
                installJob?.cancel()
                installJob = null
                _uiState.update { it.copy(addSheetState = AddSheetState.Closed) }
            }

            else -> {}
        }
    }

    private fun handleMove(event: AddonManagerEvent) {
        val state = _uiState.value
        val list = if (state.selectedCategory == null) state.flattenedVisibleAddons else state.visibleAddons
        val addon = if (event is AddonManagerEvent.MoveUp) event.addon else (event as AddonManagerEvent.MoveDown).addon
        val index = list.indexOfFirst { it.transportUrl == addon.transportUrl }
        val neighbor =
            if (event is AddonManagerEvent.MoveUp) {
                list.getOrNull(index - 1)
            } else {
                list.getOrNull(index + 1)
            } ?: return

        viewModelScope.launch {
            addonRepository.move(addon.transportUrl, neighbor.position)
        }
    }

    private fun confirmRemove() {
        val target = _uiState.value.removeTarget ?: return
        _uiState.update { it.copy(removeTarget = null) }
        viewModelScope.launch {
            addonRepository.remove(target.transportUrl)
            _effects.emit(
                AddonManagerEffect.ShowMessage(
                    Res.string.addon_removed_success,
                    listOf(target.transportUrl.toDisplayHost()),
                ),
            )
        }
    }

    private fun handleListEvent(event: AddonManagerEvent) {
        when (event) {
            AddonManagerEvent.RefreshAll -> {
                handleRefreshAll()
            }

            is AddonManagerEvent.SetEnabled -> {
                if (!_uiState.value.isFamilyMode || !event.addon.isAdult) {
                    viewModelScope.launch {
                        addonRepository.setEnabled(event.addon.transportUrl, event.enabled)
                    }
                }
            }

            is AddonManagerEvent.Refresh -> {
                handleRefresh(event.addon)
            }

            is AddonManagerEvent.CopyUrl -> {
                viewModelScope.launch {
                    _effects.emit(AddonManagerEffect.CopyToClipboard(event.addon.transportUrl))
                    _effects.emit(AddonManagerEffect.ShowMessage(Res.string.addon_copied_clipboard))
                }
            }

            is AddonManagerEvent.OpenConfigure -> {
                AddonUrlBuilder.configureUrl(event.addon.transportUrl)?.let { url ->
                    viewModelScope.launch { _effects.emit(AddonManagerEffect.OpenUrl(url)) }
                }
            }

            AddonManagerEvent.AddCinemeta -> {
                viewModelScope.launch { addonRepository.install(CINEMETA_URL) }
            }

            AddonManagerEvent.RetrySeed -> {
                runSeed()
            }

            else -> {}
        }
    }

    private fun handleRefreshAll() {
        if (_uiState.value.isRefreshingAll) return
        _uiState.update { it.copy(isRefreshingAll = true, refreshProgress = null) }
        viewModelScope.launch {
            val summary =
                refreshAllAddons { done, total ->
                    _uiState.update { it.copy(refreshProgress = done to total) }
                }
            _uiState.update {
                it.copy(
                    isRefreshingAll = false,
                    refreshProgress = null,
                    failedRefreshAddons = summary.failed.toSet(),
                )
            }
            if (summary.failed.isEmpty()) {
                _effects.emit(
                    AddonManagerEffect.ShowMessage(Res.string.addon_refresh_all_success, listOf(summary.updated)),
                )
            } else {
                _effects.emit(
                    AddonManagerEffect.ShowMessage(
                        Res.string.addon_refresh_all_partial,
                        listOf(summary.updated, summary.failed.size),
                    ),
                )
            }
        }
    }

    private fun handleRefresh(addon: Addon) {
        viewModelScope.launch {
            when (val outcome = addonRepository.refresh(addon.transportUrl)) {
                is Outcome.Success -> {
                    _uiState.update { it.copy(failedRefreshAddons = it.failedRefreshAddons - addon.manifest.name) }
                    _effects.emit(AddonManagerEffect.ShowMessage(Res.string.addon_updated_success))
                }

                is Outcome.Failure -> {
                    _uiState.update { it.copy(failedRefreshAddons = it.failedRefreshAddons + addon.manifest.name) }
                    val message = outcome.error.toUserMessage()
                    _effects.emit(AddonManagerEffect.ShowMessage(message.resId, message.formatArgs))
                }
            }
        }
    }

    private fun runSeed() {
        _uiState.update { it.copy(seedLoading = true, seedFailed = false) }
        viewModelScope.launch {
            when (ensureDefaultAddons()) {
                is Outcome.Success -> _uiState.update { it.copy(seedLoading = false, seedFailed = false) }
                is Outcome.Failure -> _uiState.update { it.copy(seedLoading = false, seedFailed = true) }
            }
        }
    }

    private fun checkAddonUrl() {
        val currentInput = _uiState.value.addSheetState as? AddSheetState.Input ?: return
        val trimmed = currentInput.url.trim()
        val normalized = AddonUrlBuilder.normalize(trimmed)
        if (trimmed.isEmpty() || normalized == null) {
            _uiState.update {
                it.copy(
                    addSheetState =
                        AddSheetState.Input(
                            url = trimmed,
                            error = AddonErrorText(Res.string.error_addon_invalid_url),
                        ),
                )
            }
            return
        }

        _uiState.update { it.copy(addSheetState = AddSheetState.Checking(url = trimmed)) }
        checkJob?.cancel()
        checkJob =
            viewModelScope.launch {
                val normalizedUrl = normalized.toString()
                when (val outcome = addonRepository.fetchManifest(normalizedUrl)) {
                    is Outcome.Success -> {
                        val manifest = outcome.value
                        val isAdultBlocked = _uiState.value.isFamilyMode && manifest.isAdult
                        _uiState.update { current ->
                            current.copy(
                                addSheetState =
                                    AddSheetState.Preview(
                                        manifest = manifest,
                                        transportUrl = normalizedUrl,
                                        displayHost = normalized.host,
                                        isHttp = normalized.scheme == "http",
                                        alreadyInstalled = current.addons.any { it.transportUrl == normalizedUrl },
                                        usable = manifest.isUsable,
                                        isAdultBlocked = isAdultBlocked,
                                    ),
                            )
                        }
                    }

                    is Outcome.Failure -> {
                        _uiState.update {
                            it.copy(
                                addSheetState =
                                    AddSheetState.Input(
                                        url = trimmed,
                                        error = outcome.error.toUserMessage(),
                                    ),
                            )
                        }
                    }
                }
            }
    }

    private fun installAddon() {
        val preview = _uiState.value.addSheetState as? AddSheetState.Preview ?: return
        if (!preview.usable || preview.isAdultBlocked) return

        _uiState.update { it.copy(addSheetState = AddSheetState.Installing(preview.transportUrl)) }
        installJob?.cancel()
        installJob =
            viewModelScope.launch {
                when (addonRepository.install(preview.transportUrl)) {
                    is Outcome.Success -> {
                        _uiState.update { it.copy(addSheetState = AddSheetState.Closed) }
                        val messageRes =
                            if (preview.alreadyInstalled) {
                                Res.string.addon_updated_name_success
                            } else {
                                Res.string.addon_installed_success
                            }
                        _effects.emit(AddonManagerEffect.ShowMessage(messageRes, listOf(preview.displayHost)))
                    }

                    is Outcome.Failure -> {
                        _uiState.update {
                            it.copy(
                                addSheetState =
                                    AddSheetState.Input(
                                        url = preview.transportUrl,
                                        error = AddonErrorText(Res.string.error_addon_network),
                                    ),
                            )
                        }
                    }
                }
            }
    }
}
