package com.masgumai.iot.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Troubleshoot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.masgumai.iot.drivers.gree.DiagnosticStepStatus
import com.masgumai.iot.drivers.gree.GreeDiagnosticStep
import com.masgumai.iot.drivers.gree.GreeDiagnosticsRunner
import com.masgumai.iot.drivers.gree.GreeDiagnosticsState
import com.masgumai.iot.ui.theme.BluePrimary
import com.masgumai.iot.ui.theme.GreenOn
import com.masgumai.iot.ui.theme.RedError
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class GreeDiagnosticsViewModel @Inject constructor(
    private val diagnosticsRunner: GreeDiagnosticsRunner
) : ViewModel() {

    private val _state = MutableStateFlow(GreeDiagnosticsState())
    val state: StateFlow<GreeDiagnosticsState> = _state.asStateFlow()

    private var job: Job? = null

    fun setTargetIpInput(ip: String) {
        _state.update { it.copy(targetIpInput = ip) }
    }

    fun startDiagnostics() {
        job?.cancel()
        val ipInput = _state.value.targetIpInput
        job = viewModelScope.launch {
            diagnosticsRunner.runDiagnostics(ipInput) { updated ->
                _state.value = updated
            }
        }
    }
}

@Composable
fun GreeDiagnosticsScreen(
    onNotify: (String) -> Unit,
    viewModel: GreeDiagnosticsViewModel = hiltViewModel(),
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val clipboardManager = LocalClipboardManager.current

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 800.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Troubleshoot,
                                contentDescription = null,
                                tint = BluePrimary,
                                modifier = Modifier.size(28.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Diagnosa Koneksi AC Gree",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Uji bertahap WiFi, broadcast, unicast /24, respons mentah, protokol V1/V2, bind, dan pembacaan status.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        OutlinedTextField(
                            value = state.targetIpInput,
                            onValueChange = viewModel::setTargetIpInput,
                            label = { Text("IP AC Gree (opsional)") },
                            placeholder = { Text("Kosongkan untuk sapu otomatis satu subnet WiFi") },
                            singleLine = true,
                            enabled = !state.isRunning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gree_diag_ip_input")
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = viewModel::startDiagnostics,
                                enabled = !state.isRunning,
                                colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("gree_diag_start_button")
                            ) {
                                if (state.isRunning) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Menguji...")
                                } else {
                                    Icon(Icons.Outlined.PlayArrow, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Mulai Diagnosa", fontWeight = FontWeight.Bold)
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    clipboardManager.setText(AnnotatedString(state.copyableReport))
                                    onNotify("Laporan diagnosa disalin (tanpa kunci/password/token).")
                                },
                                enabled = state.copyableReport.isNotBlank() && !state.isRunning,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("gree_diag_copy_button")
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Salin Laporan")
                            }
                        }
                    }
                }
            }

            if (state.detectedIp != null || state.detectedMac != null || state.detectedProtocol != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gree_diag_device_summary")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Ringkasan Perangkat Terdeteksi",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            SummaryInfoRow("IP", state.detectedIp ?: "-")
                            SummaryInfoRow("MAC", state.detectedMac ?: "-")
                            SummaryInfoRow("Firmware 'ver'", state.detectedVer ?: "-")
                            SummaryInfoRow("Versi Protokol", state.detectedProtocol ?: "-")
                        }
                    }
                }
            }

            items(state.steps, key = { it.id }) { step ->
                DiagnosticStepCard(step = step)
            }
        }
    }
}

@Composable
private fun SummaryInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun DiagnosticStepCard(step: GreeDiagnosticStep) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("gree_diag_step_${step.code}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.minimumInteractiveComponentSize(),
                contentAlignment = Alignment.Center
            ) {
                when (step.status) {
                    DiagnosticStepStatus.PASS -> Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Langkah ${step.code} berhasil",
                        tint = GreenOn,
                        modifier = Modifier.size(28.dp)
                    )
                    DiagnosticStepStatus.FAIL -> Icon(
                        imageVector = Icons.Filled.Cancel,
                        contentDescription = "Langkah ${step.code} gagal",
                        tint = RedError,
                        modifier = Modifier.size(28.dp)
                    )
                    DiagnosticStepStatus.RUNNING -> CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.5.dp,
                        color = BluePrimary
                    )
                    DiagnosticStepStatus.PENDING -> Icon(
                        imageVector = Icons.Outlined.RadioButtonUnchecked,
                        contentDescription = "Menunggu",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "(${step.code}) ${step.title}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = step.detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
