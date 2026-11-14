package com.agorevski.haymaker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.agorevski.haymaker.app
import com.agorevski.haymaker.audio.Sfx
import com.agorevski.haymaker.data.GameProfileStore
import com.agorevski.haymaker.data.ProfileMeta
import com.agorevski.haymaker.data.ProfileRepository
import com.agorevski.haymaker.game.Career
import com.agorevski.haymaker.game.OpponentRoster
import com.agorevski.haymaker.game.PlayerArchetypes
import com.agorevski.haymaker.game.PlayerProfile
import com.agorevski.haymaker.game.SaveCodec
import com.agorevski.haymaker.ui.art.Portrait
import com.agorevski.haymaker.ui.components.RetroButton
import com.agorevski.haymaker.ui.components.RetroDialog
import com.agorevski.haymaker.ui.components.RetroPanel
import com.agorevski.haymaker.ui.components.RetroScreen
import com.agorevski.haymaker.ui.modes.lookOf
import com.agorevski.haymaker.ui.theme.Retro

private fun gameProfileOf(repo: ProfileRepository, meta: ProfileMeta): PlayerProfile? =
    repo.readSectionRaw(meta.id, GameProfileStore.SECTION)?.let { runCatching { SaveCodec.decodeProfile(it) }.getOrNull() }
        ?.copy(archetypeId = meta.archetypeId ?: "brawler")

@Composable
fun ProfilesScreen(onBack: (() -> Unit)?, onDone: () -> Unit) {
    val app = LocalContext.current.app
    val index by app.profiles.index.collectAsState()
    var creating by rememberSaveable { mutableStateOf(index.profiles.isEmpty()) }
    var name by rememberSaveable { mutableStateOf("") }
    var archetypeId by rememberSaveable { mutableStateOf(PlayerArchetypes.all.first().id) }
    var confirmDelete by remember { mutableStateOf<ProfileMeta?>(null) }
    var renaming by remember { mutableStateOf<ProfileMeta?>(null) }

    RetroScreen("PROFILES", onBack) {
        LazyVerticalGrid(
            GridCells.Adaptive(340.dp), Modifier.fillMaxSize().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(index.profiles, key = { it.id }) { p ->
                val active = p.id == index.activeId
                val gp = remember(p, index) { gameProfileOf(app.profiles, p) }
                val cal = remember(p.id, index) { app.profiles.readSection(p.id, ProfileRepository.SECTION_CALIBRATION) != null }
                Column(
                    Modifier.fillMaxWidth().background(if (active) Retro.PanelLight else Retro.Panel).border(3.dp, if (active) Retro.Yellow else Retro.Grey)
                        .clickable {
                            app.profiles.setActive(p.id); app.onActiveProfileChanged()
                            app.audio.playSfx(Sfx.MENU_SELECT); app.haptics.click(); onDone()
                        }.padding(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val look = remember(gp, p.archetypeId) { gp?.let { lookOf(it) } ?: PlayerArchetypes.byId(p.archetypeId ?: "brawler").look }
                        Portrait(look, Modifier.size(56.dp))
                        Column(Modifier.weight(1f)) {
                            Text((if (active) "> " else "") + p.name, color = if (active) Retro.Yellow else Retro.White, style = MaterialTheme.typography.titleMedium)
                            Text(PlayerArchetypes.byId(p.archetypeId ?: "brawler").name.uppercase(), color = Retro.Grey, style = MaterialTheme.typography.bodySmall)
                            Text(if (cal) "CALIBRATED" else "NOT CALIBRATED", color = if (cal) Retro.Green else Retro.Red, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    val c = gp?.career
                    val league = c?.let { OpponentRoster.leagues.getOrNull(Career.nextOpponent(it)?.league ?: OpponentRoster.leagues.lastIndex)?.name } ?: OpponentRoster.leagues.first().name
                    Text("CAREER: ${league.uppercase()}  ${c?.let { "${it.wins}-${it.losses}-${it.draws}" } ?: "0-0-0"}", color = Retro.Cyan, style = MaterialTheme.typography.bodySmall)
                    Text("BEST ARCADE: ${"%,d".format(gp?.arcade?.bestScore ?: 0)}   ACHIEVEMENTS: ${gp?.achievements?.size ?: 0}", color = Retro.Cyan, style = MaterialTheme.typography.bodySmall)
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.End) {
                        Text("RENAME", color = Retro.Cyan, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.clickable(role = Role.Button) { renaming = p }.padding(8.dp))
                        Text("DELETE", color = Retro.Red, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.clickable(role = Role.Button) { confirmDelete = p }.padding(8.dp))
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                if (!creating) {
                    RetroButton("+ NEW PROFILE", { creating = true }, Modifier.fillMaxWidth(), color = Retro.Green)
                } else {
                    RetroPanel(Modifier.fillMaxWidth(), border = Retro.Green) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("NEW PLAYER NAME", color = Retro.Green, style = MaterialTheme.typography.bodyLarge)
                            NameField(name) { name = it }
                            Text("ARCHETYPE (cosmetic only - everyone fights the same)", color = Retro.White, style = MaterialTheme.typography.bodySmall)
                            ArchetypePicker(archetypeId) { archetypeId = it; app.audio.playSfx(Sfx.MENU_MOVE) }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                RetroButton("CREATE", {
                                    app.profiles.create(name.ifBlank { "PLAYER ${index.profiles.size + 1}" }, archetypeId)
                                    app.onActiveProfileChanged()
                                    app.audio.playSfx(Sfx.MENU_SELECT)
                                    name = ""; creating = false
                                    onDone()
                                }, Modifier.weight(1f), color = Retro.Green)
                                if (index.profiles.isNotEmpty()) RetroButton("CANCEL", { creating = false }, Modifier.weight(1f), color = Retro.Grey)
                            }
                        }
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(24.dp)) }
        }
        confirmDelete?.let { p ->
            RetroDialog({ confirmDelete = null }, border = Retro.Red) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("DELETE ${p.name}?", color = Retro.Red, style = MaterialTheme.typography.titleMedium)
                    Text("Career, scores, calibration and unlocks for this profile will be erased. This cannot be undone.", color = Retro.White, style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RetroButton("DELETE", {
                            app.profiles.delete(p.id); app.onActiveProfileChanged(); app.audio.playSfx(Sfx.MENU_BACK)
                            confirmDelete = null
                            if (app.profiles.profiles().isEmpty()) creating = true
                        }, Modifier.weight(1f), color = Retro.Red)
                        RetroButton("KEEP", { confirmDelete = null }, Modifier.weight(1f), color = Retro.Grey)
                    }
                }
            }
        }
        renaming?.let { p ->
            var newName by remember(p.id) { mutableStateOf(p.name) }
            RetroDialog({ renaming = null }, border = Retro.Cyan) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("RENAME", color = Retro.Cyan, style = MaterialTheme.typography.titleMedium)
                    NameField(newName) { newName = it }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RetroButton("SAVE", { if (newName.isNotBlank()) app.profiles.rename(p.id, newName); renaming = null }, Modifier.weight(1f), color = Retro.Green)
                        RetroButton("CANCEL", { renaming = null }, Modifier.weight(1f), color = Retro.Grey)
                    }
                }
            }
        }
    }
}

@Composable
private fun NameField(value: String, onChange: (String) -> Unit) {
    BasicTextField(
        value = value,
        onValueChange = { onChange(it.take(ProfileRepository.MAX_NAME_LENGTH)) },
        singleLine = true,
        textStyle = MaterialTheme.typography.titleMedium.copy(color = Retro.Yellow),
        cursorBrush = SolidColor(Retro.Yellow),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Done),
        modifier = Modifier.fillMaxWidth().background(Retro.Background).border(2.dp, Retro.Yellow).padding(12.dp),
    )
}

/** Archetype grid with pixel-art portraits. */
@Composable
fun ArchetypePicker(selected: String, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PlayerArchetypes.all.chunked(2).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { a ->
                    val sel = a.id == selected
                    Row(
                        Modifier.weight(1f).fillMaxHeight().background(if (sel) Retro.PanelLight else Retro.Background).border(2.dp, if (sel) Retro.Yellow else Retro.PanelLight)
                            .clickable(role = Role.RadioButton) { onSelect(a.id) }.padding(6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Portrait(a.look, Modifier.size(44.dp))
                        Column {
                            Text(a.name.removePrefix("The ").uppercase(), color = if (sel) Retro.Yellow else Retro.Cyan, style = MaterialTheme.typography.bodySmall)
                            Text(a.description, color = Retro.Grey, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}
