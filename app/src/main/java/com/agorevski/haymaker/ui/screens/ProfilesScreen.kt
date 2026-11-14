package com.agorevski.haymaker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.agorevski.haymaker.Modules
import com.agorevski.haymaker.app
import com.agorevski.haymaker.audio.Sfx
import com.agorevski.haymaker.data.ProfileRepository
import com.agorevski.haymaker.ui.components.RetroButton
import com.agorevski.haymaker.ui.components.RetroPanel
import com.agorevski.haymaker.ui.components.RetroScreen
import com.agorevski.haymaker.ui.theme.Retro

@Composable
fun ProfilesScreen(onBack: (() -> Unit)?, onDone: () -> Unit) {
    val app = LocalContext.current.app
    val index by app.profiles.index.collectAsState()
    var creating by rememberSaveable { mutableStateOf(index.profiles.isEmpty()) }
    var name by rememberSaveable { mutableStateOf("") }
    var archetypeId by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmDelete by rememberSaveable { mutableStateOf<String?>(null) }
    val archetypes = remember { Modules.archetypes() }

    RetroScreen("PROFILES", onBack) {
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            items(index.profiles, key = { it.id }) { p ->
                val active = p.id == index.activeId
                Row(
                    Modifier.widthIn(max = 720.dp).fillMaxWidth()
                        .background(if (active) Retro.PanelLight else Retro.Panel)
                        .border(3.dp, if (active) Retro.Yellow else Retro.Grey)
                        .clickable {
                            app.profiles.setActive(p.id); app.onActiveProfileChanged()
                            app.audio.playSfx(Sfx.MENU_SELECT); onDone()
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text((if (active) "> " else "  ") + p.name, color = if (active) Retro.Yellow else Retro.White, style = MaterialTheme.typography.titleMedium)
                        val cal = remember(p.id, index) { app.profiles.readSection(p.id, ProfileRepository.SECTION_CALIBRATION) != null }
                        Text(
                            (p.archetypeId?.let { "$it  " } ?: "") + if (cal) "CALIBRATED" else "NOT CALIBRATED",
                            color = Retro.Grey, style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    val confirming = confirmDelete == p.id
                    Text(
                        if (confirming) "SURE?" else "DEL", color = Retro.Red, style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.clickable {
                            if (confirming) { app.profiles.delete(p.id); app.onActiveProfileChanged(); confirmDelete = null }
                            else confirmDelete = p.id
                        }.padding(8.dp),
                    )
                }
            }
            item {
                Spacer(Modifier.height(8.dp))
                if (!creating) {
                    RetroButton("+ NEW PROFILE", { creating = true }, Modifier.widthIn(max = 720.dp).fillMaxWidth(), color = Retro.Green)
                } else {
                    RetroPanel(Modifier.widthIn(max = 720.dp).fillMaxWidth(), border = Retro.Green) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("NEW PLAYER NAME", color = Retro.Green, style = MaterialTheme.typography.bodyLarge)
                            BasicTextField(
                                value = name,
                                onValueChange = { name = it.take(ProfileRepository.MAX_NAME_LENGTH) },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.titleMedium.copy(color = Retro.Yellow),
                                cursorBrush = SolidColor(Retro.Yellow),
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Done),
                                modifier = Modifier.fillMaxWidth().background(Retro.Background).border(2.dp, Retro.Yellow).padding(12.dp),
                            )
                            when (val a = archetypes) {
                                is Modules.Result.Ok -> {
                                    Text("ARCHETYPE (cosmetic)", color = Retro.White, style = MaterialTheme.typography.bodyMedium)
                                    a.value.forEach { arch ->
                                        val sel = archetypeId == arch.id
                                        Column(
                                            Modifier.fillMaxWidth().border(2.dp, if (sel) Retro.Yellow else Retro.PanelLight)
                                                .clickable { archetypeId = arch.id }.padding(8.dp),
                                        ) {
                                            Text(arch.name, color = if (sel) Retro.Yellow else Retro.Cyan, style = MaterialTheme.typography.bodyLarge)
                                            Text(arch.description, color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                                is Modules.Result.NotReady -> Text("Archetypes: choose later in CUSTOMIZE (${a.message})", color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                RetroButton("CREATE", {
                                    app.profiles.create(name.ifBlank { "PLAYER ${index.profiles.size + 1}" }, archetypeId)
                                    app.onActiveProfileChanged()
                                    app.audio.playSfx(Sfx.MENU_SELECT)
                                    name = ""; creating = false
                                    onDone()
                                }, Modifier.weight(1f), color = Retro.Green)
                                if (index.profiles.isNotEmpty()) {
                                    RetroButton("CANCEL", { creating = false }, Modifier.width(160.dp), color = Retro.Grey)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
