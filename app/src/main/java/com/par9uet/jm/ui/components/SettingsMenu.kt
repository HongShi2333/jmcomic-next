package com.par9uet.jm.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
internal fun SettingsPageHeading(title: String, modifier: Modifier = Modifier) {
    Text(
        title,
        modifier = modifier.semantics { heading() }.padding(start = 8.dp, top = 8.dp, bottom = 12.dp),
        style = MaterialTheme.typography.headlineLarge,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
internal fun SettingsMenuHeading(title: String) {
    Text(
        title,
        modifier = Modifier.semantics { heading() }.padding(start = 16.dp, top = 14.dp, bottom = 6.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
internal fun SettingsMenuGroup(title: String? = null, content: @Composable () -> Unit) {
    Column {
        title?.let { SettingsMenuHeading(it) }
        Column(
            modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) { content() }
    }
}

internal fun settingsRowShape(index: Int, lastIndex: Int): Shape {
    val top = if (index == 0) 24.dp else 6.dp
    val bottom = if (index == lastIndex) 24.dp else 6.dp
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

@Composable
internal fun SettingsMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    highlighted: Boolean = false,
    matched: Boolean = false,
    shape: Shape = RectangleShape,
    destructive: Boolean = false,
    checked: Boolean? = null,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val interaction = when {
        checked != null && onCheckedChange != null ->
            Modifier.toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange)
        onClick != null -> Modifier.clickable(role = Role.Button, onClick = onClick)
        else -> Modifier
    }
    ListItem(
        modifier = Modifier.fillMaxWidth().clip(shape)
            .then(if (highlighted) Modifier.border(1.dp, colors.primary, shape) else Modifier)
            .then(interaction),
        headlineContent = { Text(title, style = MaterialTheme.typography.bodyLarge) },
        supportingContent = subtitle?.let { value -> { Text(value) } },
        leadingContent = {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = when {
                    destructive -> colors.error
                    highlighted || matched -> colors.primary
                    else -> colors.onSurfaceVariant
                },
            )
        },
        trailingContent = if (checked != null) {
            {
                Switch(checked = checked, onCheckedChange = null, enabled = onCheckedChange != null)
            }
        } else null,
        colors = ListItemDefaults.colors(
            containerColor = when {
                highlighted -> colors.primaryContainer
                matched -> colors.secondaryContainer
                else -> colors.surfaceContainerLow
            },
            headlineColor = when {
                highlighted -> colors.onPrimaryContainer
                destructive -> colors.error
                else -> colors.onSurface
            },
            supportingColor = if (highlighted) colors.onPrimaryContainer else colors.onSurfaceVariant,
        ),
    )
}
