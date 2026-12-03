package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.Workspace
import com.example.ui.theme.LocalHospColors

@Composable
fun WorkspaceBrandIcon(
    workspace: Workspace,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val iconRes = if (workspace == Workspace.HOSPITAL) {
        R.drawable.ic_brand_hospital
    } else {
        R.drawable.ic_brand_personal
    }
    val desc = if (workspace == Workspace.HOSPITAL) {
        "MedDesk Hospital Icon"
    } else {
        "Personal Workspace Icon"
    }
    Icon(
        painter = painterResource(id = iconRes),
        contentDescription = desc,
        tint = tint,
        modifier = modifier
    )
}

@Composable
fun WorkspaceTopBar(
    title: String,
    subtitle: String,
    activeWorkspace: Workspace,
    onWorkspaceSelected: (Workspace) -> Unit,
    personalVaultLocked: Boolean = false,
    headerAction: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val hospColors = LocalHospColors.current
    val barBg by animateColorAsState(
        targetValue = hospColors.topBarColor,
        label = "workspaceTopBarColor"
    )
    val onBar = hospColors.onTopBarColor
    val currentDensity = LocalDensity.current
    val cappedTopBarDensity = Density(
        density = currentDensity.density,
        fontScale = minOf(currentDensity.fontScale, 1.1f)
    )

    CompositionLocalProvider(LocalDensity provides cappedTopBarDensity) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            color = barBg,
            contentColor = onBar,
            shadowElevation = 2.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = onBar.copy(alpha = 0.14f),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            WorkspaceBrandIcon(
                                workspace = activeWorkspace,
                                tint = onBar,
                                modifier = Modifier
                                    .size(22.dp)
                                    .testTag("workspace_brand_icon_${activeWorkspace.name}")
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = onBar,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("workspace_top_title")
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = onBar.copy(alpha = 0.85f),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (headerAction != null) {
                    headerAction()
                }

                // Sleek Segmented Pill Switcher ("Hospital" | "Personal")
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color.Black.copy(alpha = 0.22f)
                ) {
                    Row(
                        modifier = Modifier.padding(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Workspace.entries.forEach { ws ->
                            val selected = activeWorkspace == ws
                            val pillBg by animateColorAsState(
                                targetValue = if (selected) Color.White else Color.Transparent,
                                label = "pillBg_${ws.name}"
                            )
                            val pillFg = if (selected) hospColors.topBarColor else onBar
                            val icon = if (ws == Workspace.HOSPITAL) {
                                Icons.Outlined.LocalHospital
                            } else {
                                Icons.Outlined.Home
                            }

                            Box(
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(pillBg)
                                    .clickable { onWorkspaceSelected(ws) }
                                    .padding(horizontal = 8.dp, vertical = 7.dp)
                                    .testTag("workspace_pill_${ws.name}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = ws.label,
                                        tint = pillFg,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = ws.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = pillFg,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (ws == Workspace.PERSONAL && personalVaultLocked && !selected) {
                                        Icon(
                                            imageVector = Icons.Outlined.Lock,
                                            contentDescription = "Protected by Personal Vault Lock",
                                            tint = pillFg.copy(alpha = 0.9f),
                                            modifier = Modifier.size(11.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
