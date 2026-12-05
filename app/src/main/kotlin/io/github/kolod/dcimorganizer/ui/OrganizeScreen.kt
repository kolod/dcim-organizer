package io.github.kolod.dcimorganizer.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.kolod.dcimorganizer.R
import io.github.kolod.dcimorganizer.Status

private const val STATUS_FADE_MS = 280

@Composable
fun OrganizeScreen(status: Status, onOrganize: () -> Unit, modifier: Modifier = Modifier) {
    val message = when (status) {
        Status.Idle -> ""
        Status.Organizing -> stringResource(R.string.status_organizing)
        is Status.Done -> when {
            status.notMoved > 0 -> pluralStringResource(R.plurals.status_done_some_skipped, status.moved, status.moved)
            status.moved == 0 -> stringResource(R.string.status_already_organized)
            else -> pluralStringResource(R.plurals.status_done, status.moved, status.moved)
        }
        is Status.Error -> stringResource(
            R.string.status_error,
            status.message ?: stringResource(R.string.error_unknown),
        )
        Status.PermissionRequired -> stringResource(R.string.status_permission_required)
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Crossfade is driven by the text so every change animates, including done -> organizing -> done.
        Crossfade(
            targetState = message,
            animationSpec = tween(durationMillis = STATUS_FADE_MS),
            label = "status",
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(top = 48.dp, start = 24.dp, end = 24.dp),
        ) { text ->
            if (text.isNotEmpty()) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (status is Status.Organizing) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center).size(120.dp),
                strokeWidth = 8.dp,
            )
        } else {
            Button(
                onClick = onOrganize,
                // align and padding come before size so the bounds stay square and CircleShape is a circle.
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 56.dp).size(180.dp),
                shape = CircleShape,
                contentPadding = PaddingValues(0.dp),
            ) {
                Text(
                    text = stringResource(R.string.organize),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                )
            }
        }
    }
}
