package de.salonapp.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.salonapp.app.R
import de.salonapp.app.ui.theme.SectionLabel
import de.salonapp.app.ui.theme.SaColors

/** Hauptaktion: Blau-Verlauf wie die Buttons der Website, mind. 52dp hoch */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, loading: Boolean = false) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier.fillMaxWidth().heightIn(min = 52.dp),
        shape = RoundedCornerShape(26.dp),
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, disabledContainerColor = SaColors.SurfaceHigh),
    ) {
        Box(
            Modifier.fillMaxWidth().heightIn(min = 52.dp)
                .then(if (enabled && !loading) Modifier.background(SaColors.BrandGradient) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            if (loading) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
            else Text(text, style = MaterialTheme.typography.labelLarge, color = Color.White, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp), textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, danger: Boolean = false, enabled: Boolean = true) {
    val color = if (danger) SaColors.Red else MaterialTheme.colorScheme.onSurface
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, if (danger) SaColors.Red.copy(alpha = 0.6f) else SaColors.Blue.copy(alpha = 0.6f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
    ) { Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }
}

@Composable
fun SaCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val colors = CardDefaults.cardColors(containerColor = Color(0x0DFFFFFF))
    val border = BorderStroke(1.dp, SaColors.Outline)
    val shape = RoundedCornerShape(14.dp)
    if (onClick != null) {
        Card(onClick = onClick, modifier = modifier.fillMaxWidth(), colors = colors, border = border, shape = shape) {
            Column(Modifier.padding(16.dp)) { content() }
        }
    } else {
        Card(modifier = modifier.fillMaxWidth(), colors = colors, border = border, shape = shape) {
            Column(Modifier.padding(16.dp)) { content() }
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), style = SectionLabel, color = SaColors.BlueGlow, modifier = modifier.padding(bottom = 8.dp))
}

@Composable
fun Logo(modifier: Modifier = Modifier, size: Int = 72) {
    Image(painterResource(R.drawable.sa_logo), contentDescription = stringResource(R.string.app_name), modifier = modifier.size(size.dp))
}

@Composable
fun BrandHeader(subtitle: String? = null) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Logo()
        Spacer(Modifier.height(8.dp))
        Row {
            Text("SALON ", style = MaterialTheme.typography.headlineSmall)
            Text("FRISEUR", style = MaterialTheme.typography.headlineSmall, color = SaColors.BlueGlow)
        }
        if (subtitle != null) {
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = SaColors.Muted, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun LoadingBox(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = SaColors.BlueGlow)
    }
}

@Composable
fun ErrorBox(message: String, onRetry: (() -> Unit)?, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(message, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.error)
        if (onRetry != null) SecondaryButton(stringResource(R.string.retry), onRetry)
    }
}

@Composable
fun EmptyBox(message: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 24.dp), contentAlignment = Alignment.Center) {
        Text(message, style = MaterialTheme.typography.bodyMedium, color = SaColors.Muted, textAlign = TextAlign.Center)
    }
}

@Composable
fun InfoBanner(text: String, modifier: Modifier = Modifier, color: Color = SaColors.Blue) {
    Surface(color = color.copy(alpha = 0.18f), shape = RoundedCornerShape(10.dp), modifier = modifier.fillMaxWidth()) {
        Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
    }
}

/** Farbiger Status-Chip für Termine */
@Composable
fun StatusChip(status: String) {
    val (label, color) = when (status) {
        "pending" -> stringResource(R.string.status_pending) to SaColors.Amber
        "confirmed" -> stringResource(R.string.status_confirmed) to SaColors.Green
        "rejected" -> stringResource(R.string.status_rejected) to SaColors.Red
        "rescheduled" -> stringResource(R.string.status_rescheduled) to SaColors.BlueGlow
        "completed" -> stringResource(R.string.status_completed) to SaColors.Green
        "no_show" -> stringResource(R.string.status_no_show) to SaColors.Amber
        "past" -> stringResource(R.string.status_past) to SaColors.Muted
        else -> stringResource(R.string.status_cancelled) to SaColors.Red
    }
    Text(
        label.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = color,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.18f)).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}
