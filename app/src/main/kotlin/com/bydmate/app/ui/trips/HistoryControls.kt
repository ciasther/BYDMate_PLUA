package com.bydmate.app.ui.trips

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Box
import com.bydmate.app.R
import com.bydmate.app.data.export.CsvExportMessage
import com.bydmate.app.ui.theme.AccentGreen
import com.bydmate.app.ui.theme.CardSurface
import com.bydmate.app.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateRangeDialog(onDismiss: () -> Unit, onConfirm: (startUtcMs: Long, endUtcMs: Long) -> Unit) {
    val pickerState = rememberDateRangePickerState()
    val start = pickerState.selectedStartDateMillis
    val end = pickerState.selectedEndDateMillis ?: start
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = start != null && end != null,
                onClick = { if (start != null && end != null) onConfirm(start, end) },
            ) { Text(stringResource(R.string.history_range_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.history_range_cancel)) }
        },
    ) {
        DateRangePicker(state = pickerState, modifier = Modifier.height(480.dp))
    }
}

@Composable
fun CsvExportButton(enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .background(if (enabled) CardSurface else CardSurface.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(R.string.history_export_csv),
            color = if (enabled) AccentGreen else TextSecondary,
            fontSize = 13.sp,
        )
    }
}

@Composable
fun CsvExportToast(message: CsvExportMessage?, onShown: () -> Unit) {
    val context = LocalContext.current
    val text = message?.let {
        if (it.fileName != null) stringResource(R.string.history_export_saved, it.fileName)
        else stringResource(R.string.history_export_failed)
    }
    LaunchedEffect(message) {
        if (text != null) {
            Toast.makeText(context, text, Toast.LENGTH_LONG).show()
            onShown()
        }
    }
}
