package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.domain.AdminStats
import com.example.domain.AppConfig
import com.example.domain.AppResult
import com.example.domain.AuditLogEntry
import com.example.domain.Profile
import com.example.domain.ReportItem
import com.example.domain.VerificationRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AdminViewModel(private val container: AppContainer) : ViewModel() {
    private val _stats = MutableStateFlow(AdminStats())
    val stats: StateFlow<AdminStats> = _stats.asStateFlow()

    private val _users = MutableStateFlow<List<Profile>>(emptyList())
    val users: StateFlow<List<Profile>> = _users.asStateFlow()

    private val _verifications = MutableStateFlow<List<VerificationRequest>>(emptyList())
    val verifications: StateFlow<List<VerificationRequest>> = _verifications.asStateFlow()

    private val _reports = MutableStateFlow<List<ReportItem>>(emptyList())
    val reports: StateFlow<List<ReportItem>> = _reports.asStateFlow()

    private val _auditLogs = MutableStateFlow<List<AuditLogEntry>>(emptyList())
    val auditLogs: StateFlow<List<AuditLogEntry>> = _auditLogs.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun refreshAll() {
        viewModelScope.launch {
            _loading.value = true
            _message.value = null
            when (val s = container.adminRepo.fetchStats()) {
                is AppResult.Success -> _stats.value = s.data
                is AppResult.Error -> _message.value = s.message
            }
            (container.adminRepo.searchUsers("") as? AppResult.Success)?.let { _users.value = it.data }
            (container.adminRepo.fetchPendingVerifications() as? AppResult.Success)?.let { _verifications.value = it.data }
            (container.adminRepo.fetchReports() as? AppResult.Success)?.let { _reports.value = it.data }
            (container.adminRepo.fetchAuditLogs() as? AppResult.Success)?.let { _auditLogs.value = it.data }
            _loading.value = false
        }
    }

    fun searchUsers(query: String) {
        viewModelScope.launch {
            when (val res = container.adminRepo.searchUsers(query)) {
                is AppResult.Success -> _users.value = res.data
                is AppResult.Error -> _message.value = res.message
            }
        }
    }

    fun toggleSuspendUser(profile: Profile, reason: String = "Policy violation") {
        viewModelScope.launch {
            val next = !profile.isSuspended
            when (val res = container.adminRepo.setUserSuspension(profile.id, next, reason)) {
                is AppResult.Success -> {
                    _users.value = _users.value.map { if (it.id == profile.id) it.copy(isSuspended = next) else it }
                    _message.value = if (next) "User suspended." else "User restored."
                    refreshAll()
                }
                is AppResult.Error -> _message.value = res.message
            }
        }
    }

    fun toggleDirectVerify(profile: Profile) {
        viewModelScope.launch {
            val next = !profile.isVerified
            when (val res = container.adminRepo.setUserVerificationDirect(profile.id, next, "Developer console")) {
                is AppResult.Success -> {
                    _users.value = _users.value.map { if (it.id == profile.id) it.copy(isVerified = next) else it }
                    _message.value = if (next) "Verified badge granted." else "Verification revoked."
                    refreshAll()
                }
                is AppResult.Error -> _message.value = res.message
            }
        }
    }

    fun reviewVerification(request: VerificationRequest, decision: String, note: String = "") {
        viewModelScope.launch {
            when (val res = container.adminRepo.reviewVerification(request.id, decision, note)) {
                is AppResult.Success -> {
                    _message.value = "Request marked $decision."
                    refreshAll()
                }
                is AppResult.Error -> _message.value = res.message
            }
        }
    }

    fun resolveReport(report: ReportItem, status: String) {
        viewModelScope.launch {
            when (val res = container.adminRepo.resolveReport(report.id, status)) {
                is AppResult.Success -> {
                    _reports.value = _reports.value.map { if (it.id == report.id) it.copy(status = status) else it }
                    _message.value = "Report $status."
                }
                is AppResult.Error -> _message.value = res.message
            }
        }
    }

    fun deleteReportedTarget(report: ReportItem) {
        viewModelScope.launch {
            val res = when (report.targetType.lowercase()) {
                "post" -> container.adminRepo.deletePostAsAdmin(report.targetId)
                "story" -> container.adminRepo.deleteStoryAsAdmin(report.targetId)
                else -> AppResult.Error("Unsupported target type: ${report.targetType}")
            }
            when (res) {
                is AppResult.Success -> {
                    container.adminRepo.resolveReport(report.id, "actioned", "Content removed")
                    _message.value = "Content removed & report actioned."
                    refreshAll()
                }
                is AppResult.Error -> _message.value = res.message
            }
        }
    }

    fun saveAppConfig(config: AppConfig, onSaved: () -> Unit) {
        viewModelScope.launch {
            when (val res = container.adminRepo.updateAppConfig(config)) {
                is AppResult.Success -> {
                    _message.value = "App configuration updated."
                    onSaved()
                }
                is AppResult.Error -> _message.value = res.message
            }
        }
    }

    fun clearMessage() {
        _message.value = null
    }
}
