package tr.tubitak.tagent.app.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import tr.tubitak.tagent.data.store.SettingsRepository

class OnboardingViewModel(private val repository: SettingsRepository) : ViewModel() {

    private val _state = MutableStateFlow(OnboardingState())
    val state: StateFlow<OnboardingState> = _state.asStateFlow()

    fun setAccessibilityEnabled(enabled: Boolean) = _state.update { it.copy(accessibilityEnabled = enabled) }

    fun onNext() = _state.update { s ->
        val next = OnboardingPage.entries.getOrElse(s.page.ordinal + 1) { s.page }
        s.copy(page = next)
    }

    fun onElderMode(v: Boolean) {
        viewModelScope.launch { repository.update { it.copy(elderMode = v) } }
    }

    fun onCheckDisclosure(checked: Boolean) = _state.update { it.copy(disclosureChecked = checked) }

    /** Onay yalnızca kutu işaretliyse kaydedilir (olumlu kullanıcı eylemi). */
    fun onAccept() {
        if (!_state.value.disclosureChecked) return
        viewModelScope.launch { repository.update { it.copy(disclosureAccepted = true) } }
        onNext()
    }

    /** Reddetmek uygulamayı kilitlemez; ajan yalnızca onay olmadan çalışmaz. */
    fun onDecline(then: () -> Unit) {
        viewModelScope.launch {
            repository.update { it.copy(disclosureAccepted = false, onboardingDone = true) }
            then()
        }
    }

    fun onFinish(then: () -> Unit) {
        viewModelScope.launch {
            repository.update { it.copy(onboardingDone = true) }
            then()
        }
    }
}
