package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.core.AppReleaseEntry
import com.example.core.AppReleaseHistory
import com.example.data.AppThemeMode
import com.example.ui.theme.LocalAppThemeMode

object AboutProjectLinks {
    const val GITHUB_REPO_URL = "https://github.com/Dazzlly/A.O.Jarvis"
    const val GITHUB_ISSUES_URL = "https://github.com/Dazzlly/A.O.Jarvis/issues"
    const val GITHUB_RELEASES_URL = "https://github.com/Dazzlly/A.O.Jarvis/releases"
    const val GITHUB_PAGES_URL = "https://dazzlly.github.io/A.O.Jarvis/"
    const val GITHUB_PAGES_MANUAL_URL = "https://dazzlly.github.io/A.O.Jarvis/#manual"
    const val GITHUB_PAGES_DEV_URL = "https://dazzlly.github.io/A.O.Jarvis/#desenvolvedores"
    const val GITHUB_PAGES_OBJECTIVE_URL = "https://dazzlly.github.io/A.O.Jarvis/#objetivo"
    const val GITHUB_PAGES_PRIVACY_URL = "https://dazzlly.github.io/A.O.Jarvis/#privacidade"
    const val GITHUB_PRIVACY_MD_URL = "https://github.com/Dazzlly/A.O.Jarvis/blob/main/PRIVACY.md"
    const val GITHUB_SECURITY_MD_URL = "https://github.com/Dazzlly/A.O.Jarvis/blob/main/SECURITY.md"
    const val GITHUB_LICENSE_URL = "https://github.com/Dazzlly/A.O.Jarvis/blob/main/LICENSE"
    const val GITHUB_THIRD_PARTY_URL = "https://github.com/Dazzlly/A.O.Jarvis/blob/main/THIRD_PARTY_LICENSES.md"
    const val GITHUB_CHANGELOG_URL = "https://github.com/Dazzlly/A.O.Jarvis/blob/main/CHANGELOG.md"
    const val GOOGLE_AI_STUDIO_URL = "https://aistudio.google.com/"
    const val FIREBASE_URL = "https://firebase.google.com/"
    const val OLLAMA_URL = "https://ollama.com/"
    const val FDROID_URL = "https://f-droid.org/"
}

private data class PlatformCredit(
    val name: String,
    val role: String,
    val url: String
)

private val PLATFORM_CREDITS = listOf(
    PlatformCredit(
        name = "Google AI Studio",
        role = "Ambiente de construção, prototipação e engenharia assistida",
        url = AboutProjectLinks.GOOGLE_AI_STUDIO_URL
    ),
    PlatformCredit(
        name = "GitHub",
        role = "Repositório oficial, Issues, Actions CI/CD, Releases e GitHub Pages",
        url = AboutProjectLinks.GITHUB_REPO_URL
    ),
    PlatformCredit(
        name = "Firebase & Google Gemini",
        role = "Firebase AI Logic, Gemini Cloud, Gemini Live, Auth e Firestore",
        url = AboutProjectLinks.FIREBASE_URL
    ),
    PlatformCredit(
        name = "Ollama & Modelos Abertos",
        role = "Inferência local e offline (Gemma, Qwen, Llama, Moondream, Phi)",
        url = AboutProjectLinks.OLLAMA_URL
    ),
    PlatformCredit(
        name = "Android, Kotlin & Jetpack Compose",
        role = "Interface Material 3, serviços nativos, visão e controle do aparelho",
        url = "https://developer.android.com/compose"
    ),
    PlatformCredit(
        name = "F-Droid",
        role = "Distribuição aberta e atualizações automáticas via repositório próprio",
        url = AboutProjectLinks.FDROID_URL
    )
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AboutAppScreen(
    currentVersionLabel: String,
    onOpenDrawer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activeTheme = LocalAppThemeMode.current
    val borderColor = if (activeTheme == AppThemeMode.TRON) {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top bar with # drawer icon + About header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    IconButton(
                        onClick = onOpenDrawer,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("open_drawer_about")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tag,
                            contentDescription = stringResource(R.string.cd_open_navigation_drawer),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Sobre o App",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "A.O.Jarvis · $currentVersionLabel · Open Source",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Image(
                                painter = painterResource(id = R.drawable.tron_data_disc_transparent),
                                contentDescription = stringResource(R.string.app_name),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }
            }

            // 1. FIRST ITEM: Official GitHub Repository Card
            item {
                OfficialGitHubRepositoryCard(
                    currentVersionLabel = currentVersionLabel,
                    borderColor = borderColor,
                    onOpenRepo = { openExternalUrl(context, AboutProjectLinks.GITHUB_REPO_URL) },
                    onOpenIssues = { openExternalUrl(context, AboutProjectLinks.GITHUB_ISSUES_URL) },
                    onOpenReleases = { openExternalUrl(context, AboutProjectLinks.GITHUB_RELEASES_URL) }
                )
            }

            // 2. SECOND ITEM: Official GitHub Pages Documentation & Guides Portal
            item {
                GitHubPagesPortalCard(
                    borderColor = borderColor,
                    onOpenPortal = { openExternalUrl(context, AboutProjectLinks.GITHUB_PAGES_URL) },
                    onOpenManual = { openExternalUrl(context, AboutProjectLinks.GITHUB_PAGES_MANUAL_URL) },
                    onOpenDevs = { openExternalUrl(context, AboutProjectLinks.GITHUB_PAGES_DEV_URL) },
                    onOpenObjective = { openExternalUrl(context, AboutProjectLinks.GITHUB_PAGES_OBJECTIVE_URL) },
                    onOpenPrivacy = { openExternalUrl(context, AboutProjectLinks.GITHUB_PAGES_PRIVACY_URL) }
                )
            }

            // 2.5 RELEASE NOTES: What changed in this build & full version history
            item {
                ReleaseHistoryCard(
                    borderColor = borderColor,
                    onOpenChangelog = { openExternalUrl(context, AboutProjectLinks.GITHUB_CHANGELOG_URL) }
                )
            }

            // 3. THIRD ITEM: Centralized & Modern Objective of the App
            item {
                AppObjectiveCard(borderColor = borderColor)
            }

            // 4. FOOTER: Platform Credits & Acknowledgments
            item {
                AcknowledgmentsFooterCard(
                    borderColor = borderColor,
                    onOpenCreditUrl = { url -> openExternalUrl(context, url) }
                )
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun OfficialGitHubRepositoryCard(
    currentVersionLabel: String,
    borderColor: Color,
    onOpenRepo: () -> Unit,
    onOpenIssues: () -> Unit,
    onOpenReleases: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.2.dp, primary.copy(alpha = 0.65f)),
        tonalElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("about_github_repo_card")
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Canvas(modifier = Modifier.matchParentSize()) {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primary.copy(alpha = 0.14f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.9f, 0f),
                        radius = size.maxDimension * 0.65f
                    )
                )
            }
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, primary.copy(alpha = 0.6f)),
                        modifier = Modifier.size(54.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            GitHubOctoGlyph(
                                tint = primary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "REPOSITÓRIO OFICIAL NO GITHUB",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = primary
                        )
                        Text(
                            text = "Dazzlly / A.O.Jarvis",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = AboutProjectLinks.GITHUB_REPO_URL,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = "Código-fonte aberto em Kotlin e Jetpack Compose, pipelines de compilação Android, releases oficiais com APK assinado, repositório F-Droid automatizado e histórico completo de versões.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        InfoKeyValueRow("Versão instalada", "$currentVersionLabel (build ${BuildConfig.VERSION_CODE})")
                        InfoKeyValueRow("Pacote Android", BuildConfig.APPLICATION_ID)
                        InfoKeyValueRow("Stack", "Kotlin · Compose M3 · Gemini · Ollama · Room · Firestore")
                        InfoKeyValueRow("Mantenedor", "Dazzlly · Comunidade Open Source")
                    }
                }

                Button(
                    onClick = onOpenRepo,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("about_open_github_repo")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Code,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Acessar Repositório Oficial", fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenIssues,
                        border = BorderStroke(1.dp, secondary.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = secondary),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("about_open_github_issues")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BugReport,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reportar Bug", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onOpenReleases,
                        border = BorderStroke(1.dp, primary.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("about_open_github_releases")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NewReleases,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Releases", maxLines = 1)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GitHubPagesPortalCard(
    borderColor: Color,
    onOpenPortal: () -> Unit,
    onOpenManual: () -> Unit,
    onOpenDevs: () -> Unit,
    onOpenObjective: () -> Unit,
    onOpenPrivacy: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("about_github_pages_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, tertiary.copy(alpha = 0.55f)),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Language,
                            contentDescription = null,
                            tint = tertiary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "GITHUB PAGES · PORTAL OFICIAL",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = tertiary
                    )
                    Text(
                        text = "Manual, Guias & Documentação",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = AboutProjectLinks.GITHUB_PAGES_URL,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = "Acesse o site oficial do projeto no GitHub Pages com o manual completo passo a passo, onde extrair chaves e integrações (Gemini, Claude, OpenAI, Ollama, Home Assistant, n8n, WhatsApp Meta, GitHub), documentação técnica para desenvolvedores e guia de contribuição.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Button(
                onClick = onOpenPortal,
                colors = ButtonDefaults.buttonColors(
                    containerColor = tertiary,
                    contentColor = MaterialTheme.colorScheme.onTertiary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("about_open_github_pages")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Saber Mais no GitHub Pages", fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onOpenManual,
                    border = BorderStroke(1.dp, primary.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("about_open_pages_manual")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Manual Completo")
                }
                OutlinedButton(
                    onClick = onOpenDevs,
                    border = BorderStroke(1.dp, primary.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("about_open_pages_devs")
                ) {
                    Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Desenvolvedores")
                }
                OutlinedButton(
                    onClick = onOpenObjective,
                    border = BorderStroke(1.dp, primary.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("about_open_pages_objective")
                ) {
                    Icon(Icons.Rounded.RocketLaunch, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Objetivo do App")
                }
                OutlinedButton(
                    onClick = { onOpenPrivacy() },
                    border = BorderStroke(1.dp, primary.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("about_open_pages_privacy")
                ) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Privacidade & LGPD")
                }
            }
        }
    }
}

@Composable
private fun ReleaseHistoryCard(
    borderColor: Color,
    onOpenChangelog: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val currentRelease = remember { AppReleaseHistory.findForVersionCode(BuildConfig.VERSION_CODE) }
    val previousReleases = remember {
        AppReleaseHistory.entries.filter { it.versionCode != currentRelease.versionCode }
    }
    var showOlderReleases by remember { mutableStateOf(false) }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("about_release_history_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, primary.copy(alpha = 0.55f)),
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "NOVIDADES & HISTÓRICO DE BUILDS",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = primary
                    )
                    Text(
                        text = "v${currentRelease.versionName} (Build ${currentRelease.versionCode})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = currentRelease.headline,
                        style = MaterialTheme.typography.bodySmall,
                        color = tertiary
                    )
                }
            }

            ReleaseNotesEntryBox(entry = currentRelease, isCurrent = true)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { showOlderReleases = !showOlderReleases },
                    border = BorderStroke(1.dp, primary.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("about_toggle_older_releases")
                ) {
                    Icon(
                        imageVector = if (showOlderReleases) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (showOlderReleases) "Ocultar anteriores" else "Ver versões anteriores (${previousReleases.size})",
                        maxLines = 1
                    )
                }
                OutlinedButton(
                    onClick = onOpenChangelog,
                    border = BorderStroke(1.dp, tertiary.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("about_open_changelog_md")
                ) {
                    Text("CHANGELOG")
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            if (showOlderReleases) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    previousReleases.forEach { release ->
                        ReleaseNotesEntryBox(entry = release, isCurrent = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReleaseNotesEntryBox(
    entry: AppReleaseEntry,
    isCurrent: Boolean
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "v${entry.versionName} · Build ${entry.versionCode}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
                if (isCurrent) {
                    Text(
                        text = "ATUAL",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }
            if (!isCurrent) {
                Text(
                    text = entry.headline,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            entry.changes.forEach { item ->
                Text(
                    text = "• $item",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun AppObjectiveCard(borderColor: Color) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("about_objective_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.size(64.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        color = primary.copy(alpha = 0.22f),
                        radius = size.minDimension / 2f,
                        style = Stroke(width = 3.dp.toPx())
                    )
                }
                Image(
                    painter = painterResource(id = R.drawable.tron_data_disc_transparent),
                    contentDescription = stringResource(R.string.app_name),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(50.dp)
                )
            }

            Text(
                text = "OBJETIVO DO APP",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = primary,
                textAlign = TextAlign.Center
            )

            Text(
                text = "Um único assistente de IA aberto, soberano e conectado a todo o seu ecossistema",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )

            Text(
                text = "O A.O.Jarvis nasceu para unir o melhor da inteligência artificial em nuvem e dos modelos locais offline em uma única experiência fluida no Android. Ele enxerga a tela, conversa por voz em tempo real, pesquisa na internet ao vivo, programa no AutoCode, executa fluxos estilo n8n, controla Casa Inteligente e integra o dispositivo inteiro respeitando a liberdade e privacidade do usuário.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ObjectivePillarRow(
                    icon = Icons.Rounded.AutoAwesome,
                    tint = primary,
                    title = "Cérebro Unificado & Internet Livre",
                    description = "Gemini Cloud, Claude, OpenAI, Groq, DeepSeek e Ollama local operando como uma única peça com pesquisa web em tempo real."
                )
                ObjectivePillarRow(
                    icon = Icons.Rounded.Memory,
                    tint = tertiary,
                    title = "Liberdade Local, LAN e Offline",
                    description = "Execute modelos compactos (Gemma 3n/4, Qwen3.5, Llama 3.2) no aparelho ou rede local com total controle de armazenamento."
                )
                ObjectivePillarRow(
                    icon = Icons.Rounded.Hub,
                    tint = secondary,
                    title = "Automação Real & Controle Total",
                    description = "Casa Inteligente, rotinas, fluxos n8n, Webhooks, Meta WhatsApp Cloud API, HUD flutuante e controle de hardware Android."
                )
                ObjectivePillarRow(
                    icon = Icons.Rounded.Shield,
                    tint = primary,
                    title = "Código Aberto & Evolução Contínua",
                    description = "Transparente, auditável no GitHub e extensível com Agentes, Skills, Plugins e AutoCode."
                )
            }
        }
    }
}

@Composable
private fun ObjectivePillarRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    description: String
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AcknowledgmentsFooterCard(
    borderColor: Color,
    onOpenCreditUrl: (String) -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("about_acknowledgments_footer")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = secondary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "AGRADECIMENTOS",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = primary
                )
            }

            Text(
                text = "Este projeto só é possível graças às plataformas e ecossistemas abertos utilizados na construção, compilação e distribuição do A.O.Jarvis:",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PLATFORM_CREDITS.forEach { credit ->
                    Surface(
                        onClick = { onOpenCreditUrl(credit.url) },
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = credit.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = credit.role,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = "Abrir ${credit.name}",
                                tint = primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(top = 6.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )

            Text(
                text = "A.O.Jarvis · Projeto Open Source por Dazzlly · Construído com Google AI Studio, GitHub, Firebase & Comunidade",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun InfoKeyValueRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End
        )
    }
}

/**
 * Ícone vetorial limpo inspirado no símbolo do GitHub (Mark) para o card do repositório oficial.
 */
@Composable
private fun GitHubOctoGlyph(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val outerR = minOf(w, h) * 0.46f
        val cx = w / 2f
        val cy = h / 2f

        // Outer ring
        drawCircle(
            color = tint,
            radius = outerR,
            center = Offset(cx, cy),
            style = Stroke(width = w * 0.08f)
        )

        // Stylized cat silhouette + branch ears inside ring
        val headPath = Path().apply {
            moveTo(cx - w * 0.22f, cy + h * 0.14f)
            cubicTo(
                cx - w * 0.27f, cy - h * 0.04f,
                cx - w * 0.22f, cy - h * 0.20f,
                cx - w * 0.14f, cy - h * 0.24f
            )
            lineTo(cx - w * 0.06f, cy - h * 0.16f)
            lineTo(cx + w * 0.06f, cy - h * 0.16f)
            lineTo(cx + w * 0.14f, cy - h * 0.24f)
            cubicTo(
                cx + w * 0.22f, cy - h * 0.20f,
                cx + w * 0.27f, cy - h * 0.04f,
                cx + w * 0.22f, cy + h * 0.14f
            )
            cubicTo(
                cx + w * 0.16f, cy + h * 0.22f,
                cx + w * 0.09f, cy + h * 0.23f,
                cx + w * 0.09f, cy + h * 0.36f
            )
            lineTo(cx - w * 0.09f, cy + h * 0.36f)
            cubicTo(
                cx - w * 0.09f, cy + h * 0.23f,
                cx - w * 0.16f, cy + h * 0.22f,
                cx - w * 0.22f, cy + h * 0.14f
            )
            close()
        }
        drawPath(path = headPath, color = tint)
    }
}

private fun openExternalUrl(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, "Não foi possível abrir o link: $url", Toast.LENGTH_SHORT).show()
    }
}
