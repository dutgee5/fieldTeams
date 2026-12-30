package com.thedone.fieldteams.ui.components


import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.thedone.fieldteams.domain.model.SyncStatus

@Composable
fun SyncStatusBadge(
    status: SyncStatus,
    modifier: Modifier = Modifier,
) {

    val (bg, fg) = when (status) {
        SyncStatus.PENDING -> Color(0xFFFFF3CD) to Color(0xFF7A5200)
        SyncStatus.SENT -> Color(0xFFD9F2E4) to Color(0xFF145A32)
        SyncStatus.ERROR -> Color(0xFFFADBD8) to Color(0xFF922B21)
        SyncStatus.CONFLICT -> Color(0xFFFDEBD0) to Color(0xFF9C4221)
    }

    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(8.dp)

    ) {
        Text(
            text = status.label, // Bekliyor | Gönderildi | Hata | Çakışma
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}