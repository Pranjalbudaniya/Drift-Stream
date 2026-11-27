package com.drift.stream

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.drift.stream.core.AppInfo
import com.drift.stream.presentation.theme.AppTheme
import com.drift.stream.resources.Res
import com.drift.stream.resources.app_name
import com.drift.stream.resources.app_version
import com.drift.stream.resources.home_placeholder
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

private val windowPadding = 24.dp
private val contentSpacing = 8.dp

@Composable
fun App(appInfo: AppInfo = koinInject()) {
    AppTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(windowPadding),
                verticalArrangement = Arrangement.spacedBy(contentSpacing, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(Res.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(
                    text = stringResource(Res.string.app_version, appInfo.versionName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(Res.string.home_placeholder),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}
