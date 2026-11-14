package com.agorevski.haymaker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.agorevski.haymaker.app
import com.agorevski.haymaker.audio.MusicTrack
import com.agorevski.haymaker.game.CosmeticItem
import com.agorevski.haymaker.game.CosmeticSlot
import com.agorevski.haymaker.game.Cosmetics
import com.agorevski.haymaker.game.Customization
import com.agorevski.haymaker.game.PlayerArchetypes
import com.agorevski.haymaker.game.PlayerProfile
import com.agorevski.haymaker.pixelart.OpponentPose
import com.agorevski.haymaker.pixelart.PlayerPose
import com.agorevski.haymaker.ui.art.AnimatedOpponent
import com.agorevski.haymaker.ui.art.AnimatedPlayer
import com.agorevski.haymaker.ui.art.Portrait
import com.agorevski.haymaker.ui.components.RetroButton
import com.agorevski.haymaker.ui.components.RetroScreen
import com.agorevski.haymaker.ui.components.RetroTabs
import com.agorevski.haymaker.ui.components.rememberMenuFx
import com.agorevski.haymaker.ui.theme.Retro

private enum class CustomTab(val title: String, val slot: CosmeticSlot?) {
    ARCHETYPE("ARCHETYPE", null), GLOVES("GLOVES", CosmeticSlot.GLOVES), TRUNKS("TRUNKS", CosmeticSlot.TRUNKS),
    STRIPE("STRIPE", CosmeticSlot.TRUNK_STRIPE), SHOES("SHOES", CosmeticSlot.SHOES), ACCESSORY("ACCESSORY", CosmeticSlot.ACCESSORY),
    HAIR("HAIR", CosmeticSlot.HAIR), HAIR_COLOR("HAIR COLOR", CosmeticSlot.HAIR_COLOR), FACIAL_HAIR("FACIAL HAIR", CosmeticSlot.FACIAL_HAIR),
    SKIN("SKIN TONE", null), ENTRANCE("ENTRANCE", CosmeticSlot.ENTRANCE),
}

private val SKIN_TONES = listOf(0xFFFFE0C4, 0xFFFFDBAC, 0xFFF1C27D, 0xFFE0AC69, 0xFFE0A070, 0xFFC68642, 0xFF8D5524, 0xFF6B4226, 0xFF4A2C1A).map { it.toInt() }

private fun Customization.get(slot: CosmeticSlot): String? = when (slot) {
    CosmeticSlot.GLOVES -> gloves; CosmeticSlot.TRUNKS -> trunks; CosmeticSlot.TRUNK_STRIPE -> trunkStripe; CosmeticSlot.SHOES -> shoes
    CosmeticSlot.ACCESSORY -> accessory; CosmeticSlot.HAIR -> hair; CosmeticSlot.HAIR_COLOR -> hairColor; CosmeticSlot.FACIAL_HAIR -> facialHair
    CosmeticSlot.ENTRANCE -> entrance
}

private fun Customization.with(slot: CosmeticSlot, id: String?): Customization = when (slot) {
    CosmeticSlot.GLOVES -> copy(gloves = id); CosmeticSlot.TRUNKS -> copy(trunks = id); CosmeticSlot.TRUNK_STRIPE -> copy(trunkStripe = id)
    CosmeticSlot.SHOES -> copy(shoes = id); CosmeticSlot.ACCESSORY -> copy(accessory = id); CosmeticSlot.HAIR -> copy(hair = id)
    CosmeticSlot.HAIR_COLOR -> copy(hairColor = id); CosmeticSlot.FACIAL_HAIR -> copy(facialHair = id)
    CosmeticSlot.ENTRANCE -> copy(entrance = id ?: "entrance_walk")
}

@Composable
fun CustomizeScreen(onBack: () -> Unit) {
    val app = LocalContext.current.app
    val fx = rememberMenuFx()
    var profile by remember { mutableStateOf(app.gameProfiles.loadActive()) }
    var tab by remember { mutableStateOf(CustomTab.ARCHETYPE) }
    var victory by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { app.audio.playMusic(MusicTrack.MENU) }
    val p = profile
    RetroScreen("CUSTOMIZE", onBack) {
        if (p == null) { Text("Create a profile first.", color = Retro.Grey, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp)); return@RetroScreen }
        fun commit(next: PlayerProfile) { fx.move(); app.gameProfiles.save(next); profile = next }
        val unlocked = remember(p) { Cosmetics.unlockedIds(p) }
        val look = remember(p) { Cosmetics.lookFor(p) }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val landscape = maxWidth > maxHeight
            val preview = @Composable { m: Modifier ->
                Column(m, horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFF101028)).border(2.dp, Retro.PanelLight).clickable { victory = !victory }) {
                            AnimatedOpponent(look, if (victory) OpponentPose.VICTORY else OpponentPose.IDLE, Modifier.fillMaxSize().padding(6.dp), fps = 5f)
                            Text("FRONT", color = Retro.Grey, style = MaterialTheme.typography.bodySmall, modifier = Modifier.align(Alignment.TopStart).padding(4.dp))
                        }
                        Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFF101028)).border(2.dp, Retro.PanelLight)) {
                            AnimatedPlayer(look, PlayerPose.GUARD_HIGH, Modifier.fillMaxSize().padding(6.dp), fps = 3f)
                            Text("IN-FIGHT", color = Retro.Grey, style = MaterialTheme.typography.bodySmall, modifier = Modifier.align(Alignment.TopStart).padding(4.dp))
                        }
                    }
                    Text("${PlayerArchetypes.byId(p.archetypeId).name.uppercase()} - tap front view to flex", color = Retro.Grey, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
                }
            }
            val controls = @Composable { m: Modifier ->
                Column(m, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    RetroTabs(CustomTab.entries.toList(), tab, { it.title }, { fx.move(); tab = it })
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        when (tab) {
                            CustomTab.ARCHETYPE -> LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(PlayerArchetypes.all, key = { it.id }) { a ->
                                    val sel = a.id == p.archetypeId
                                    Row(
                                        Modifier.fillMaxWidth().background(if (sel) Retro.PanelLight else Retro.Panel).border(3.dp, if (sel) Retro.Yellow else Retro.PanelLight)
                                            .clickable(role = Role.RadioButton) { commit(p.copy(archetypeId = a.id)) }.padding(6.dp),
                                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Portrait(Cosmetics.applyTo(a.look, p.customization, unlocked), Modifier.size(44.dp))
                                        Column {
                                            Text(a.name.removePrefix("The ").uppercase(), color = if (sel) Retro.Yellow else Retro.White, style = MaterialTheme.typography.bodySmall)
                                            Text(a.description, color = Retro.Grey, style = MaterialTheme.typography.labelSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                            CustomTab.SKIN -> LazyVerticalGrid(GridCells.Adaptive(64.dp), Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                item { ItemTile("DEFAULT", null, p.customization.skinTone == null, false, null) { commit(p.copy(customization = p.customization.copy(skinTone = null))) } }
                                items(SKIN_TONES) { c -> ItemTile("", c, p.customization.skinTone == c, false, null) { commit(p.copy(customization = p.customization.copy(skinTone = c))) } }
                            }
                            else -> {
                                val slot = tab.slot!!
                                val items = remember(slot) { Cosmetics.bySlot(slot) }
                                val cur = p.customization.get(slot)
                                Column {
                                    val selItem = Cosmetics.byId(cur)
                                    Text(selItem?.let { "${it.name}: ${it.description}" } ?: "Archetype default", color = Retro.Cyan, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                    Spacer(Modifier.height(4.dp))
                                    LazyVerticalGrid(GridCells.Adaptive(if (slot == CosmeticSlot.ENTRANCE) 150.dp else 96.dp), Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (slot != CosmeticSlot.ENTRANCE) item { ItemTile("DEFAULT", null, cur == null, false, null) { commit(p.copy(customization = p.customization.with(slot, null))) } }
                                        items(items, key = { it.id }) { item -> CosmeticTile(item, cur == item.id, item.id in unlocked) { commit(p.copy(customization = p.customization.with(slot, item.id))) } }
                                    }
                                }
                            }
                        }
                    }
                    RetroButton("RESET TO ARCHETYPE LOOK", { commit(p.copy(customization = Customization(entrance = p.customization.entrance))) }, Modifier.fillMaxWidth(), color = Retro.Grey)
                }
            }
            if (landscape) Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                preview(Modifier.weight(0.8f).fillMaxHeight().padding(bottom = 8.dp))
                controls(Modifier.weight(1.2f).fillMaxHeight())
            } else Column(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                preview(Modifier.fillMaxWidth().weight(0.8f))
                controls(Modifier.fillMaxWidth().weight(1.2f))
            }
        }
    }
}

@Composable
private fun CosmeticTile(item: CosmeticItem, selected: Boolean, unlocked: Boolean, onPick: () -> Unit) {
    ItemTile(item.name, item.color, selected, !unlocked, if (!unlocked) item.unlock.describe() else null, onPick)
}

@Composable
private fun ItemTile(name: String, color: Int?, selected: Boolean, locked: Boolean, lockText: String?, onPick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(if (selected) Retro.PanelLight else Retro.Panel)
            .border(3.dp, when { selected -> Retro.Yellow; locked -> Retro.Panel; else -> Retro.PanelLight })
            .clickable(enabled = !locked, role = Role.RadioButton, onClick = onPick).padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (color != null) Box(Modifier.size(28.dp).background(if (locked) Color(color).copy(alpha = 0.25f) else Color(color)).border(2.dp, Color.Black))
        if (name.isNotEmpty()) Text(name.uppercase(), color = if (locked) Retro.Grey else if (selected) Retro.Yellow else Retro.White, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 2)
        if (lockText != null) Text("LOCKED: $lockText", color = Retro.Red, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
    }
}
