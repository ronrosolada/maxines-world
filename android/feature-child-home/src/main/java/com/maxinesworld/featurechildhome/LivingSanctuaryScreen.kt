package com.maxinesworld.featurechildhome

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.speech.tts.TextToSpeech
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maxinesworld.coredesignsystem.theme.LocalAnimationsDisabled
import com.maxinesworld.featurerewards.*
import java.util.Locale
import java.util.Calendar

@Composable
fun LivingSanctuaryRoute(
    onBack: () -> Unit,
    viewModel: LivingSanctuaryViewModel,
    onOpenJournal: () -> Unit = {},
) {
    val scene by viewModel.scene.collectAsStateWithLifecycle()
    val decorations by viewModel.decorations.collectAsStateWithLifecycle()
    LivingSanctuaryScreen(scene, onBack, onOpenJournal, decorations)
}

@Composable
fun LivingSanctuaryScreen(
    scene: SanctuaryScene,
    onBack: () -> Unit,
    onOpenJournal: () -> Unit = {},
    decorations: List<TreatShopItem> = emptyList(),
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalAnimationsDisabled.current
    val audio = remember { SanctuaryAudioEngine(context) }
    var filipino by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf<WildlifeHabitatAffinity?>(null) }
    var miloMessage by remember { mutableStateOf<String?>(null) }
    var chosenTreat by remember { mutableStateOf<SanctuaryTreat?>(null) }
    var fedBadge by remember { mutableStateOf<String?>(null) }
    val timePeriod = remember { SanctuaryCareEngine.timePeriod(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        tts = TextToSpeech(context) { status -> ttsReady = status == TextToSpeech.SUCCESS }
        onDispose { tts?.shutdown(); audio.close() }
    }
    LaunchedEffect(timePeriod) { audio.ambientCue(timePeriod == SanctuaryTimePeriod.NIGHT) }
    // G-A4: name a just-bought decoration once, the first time she sees it here.
    LaunchedEffect(decorations) {
        if (decorations.isEmpty()) return@LaunchedEffect
        val prefs = context.getSharedPreferences("sanctuary_decorations", android.content.Context.MODE_PRIVATE)
        val seen = prefs.getStringSet("seen", emptySet()) ?: emptySet()
        val fresh = decorations.filterNot { it.id in seen }
        if (fresh.isNotEmpty()) {
            val names = fresh.joinToString(", ") { it.name }
            miloMessage = if (filipino) {
                "Bago sa tahanan ni Milo: $names!"
            } else {
                "New in Milo's home: $names!"
            }
            prefs.edit().putStringSet("seen", seen + fresh.map { it.id }).apply()
        }
    }

    var careBarHeight by remember { mutableStateOf(96.dp) }
    val density = LocalDensity.current
    Box(Modifier.fillMaxSize().background(Color(0xFFCCE8C7))) {
        Image(painterResource(R.drawable.sanctuary_backdrop), null, Modifier.fillMaxSize().graphicsLayer { translationX = -8f }, contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(atmosphereColor(timePeriod)))
        BoxWithConstraints(Modifier.fillMaxSize()) {
            scene.residents.sortedBy { it.anchor.zIndex }.forEach { resident ->
                val awake = SanctuaryCareEngine.isAwake(resident.species.activityPeriod, timePeriod)
                val layout = sanctuaryResidentLayout(
                    anchor = resident.anchor,
                    width = maxWidth,
                    height = maxHeight,
                    careBarHeight = careBarHeight,
                )
                ResidentAnimal(resident, reduceMotion, awake, fedBadge == resident.species.badgeId, Modifier
                    .offset(layout.left, layout.top)
                    .size(layout.size)
                    .clickable {
                        val treat = chosenTreat
                        if (treat != null) {
                            val result = SanctuaryCareEngine.feed(resident.species, treat)
                            miloMessage = if (filipino) result.messageFilipino else result.messageEnglish
                            if (result.accepted) { fedBadge = resident.species.badgeId; audio.feedingMunch() } else audio.discovery()
                            chosenTreat = null
                        } else { selected = resident.species; audio.discovery() }
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                    })
            }
            MiloResident(reduceMotion, Modifier.align(Alignment.BottomStart).padding(start = 38.dp, bottom = 30.dp).size(150.dp),
                onPet = { audio.purr(); haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove); miloMessage = if (filipino) "Prrrr! Salamat sa lambing!" else "Prrrr! Thank you for the pets!" },
                onTap = { miloMessage = if (scene.residents.isEmpty()) "Keep learning and wildlife friends will visit!" else "We have ${scene.residents.size} wildlife friends visiting today!" })
        }
        CareBar(
            chosenTreat,
            filipino,
            { chosenTreat = it },
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 74.dp)
                .onSizeChanged { careBarHeight = density.run { it.height.toDp() } },
        )
        Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            FilledIconButton(onClick = onBack, modifier = Modifier.size(56.dp).semantics { contentDescription = "Exit sanctuary" }) { Icon(Icons.Default.ArrowBack, null) }
            FilledIconButton(
                onClick = onOpenJournal,
                modifier = Modifier.size(56.dp).semantics { contentDescription = "Open Ranger Journal camera" },
            ) {
                Icon(Icons.Default.PhotoCamera, null)
            }
            FilledTonalButton(onClick = { filipino = !filipino }, modifier = Modifier.heightIn(min = 52.dp)) {
                Icon(Icons.Default.Language, null); Spacer(Modifier.width(8.dp)); Text(if (filipino) "Filipino" else "English", fontWeight = FontWeight.Bold)
            }
        }
        if (decorations.isNotEmpty()) {
            Column(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 88.dp, start = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    if (filipino) "Mga palamuti ni Milo" else "Milo's decorations",
                    color = Color(0xFF23433A),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                )
                decorations.forEach { item ->
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = Color.White.copy(alpha = 0.9f),
                        shadowElevation = 1.dp,
                        modifier = Modifier
                            .clickable {
                                miloMessage = if (filipino) {
                                    "${item.name}. Palamuti para sa tahanan ni Milo."
                                } else {
                                    "${item.name}. ${item.description}"
                                }
                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            }
                            .semantics(mergeDescendants = true) {
                                contentDescription = if (filipino) {
                                    "Palamuti ni Milo: ${item.name}"
                                } else {
                                    "Milo's decoration: ${item.name}"
                                }
                            },
                    ) {
                        Row(
                            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Default.Pets, null, tint = Color(0xFF2E7D6E), modifier = Modifier.size(16.dp))
                            Text(item.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF23433A))
                        }
                    }
                }
            }
        }
        miloMessage?.let { Surface(Modifier.align(Alignment.Center).padding(22.dp).widthIn(max = 420.dp), RoundedCornerShape(20.dp), color = Color.White.copy(.94f)) { Text(it, Modifier.padding(16.dp), fontSize = 17.sp, fontWeight = FontWeight.Bold) } }
    }
    selected?.let { animal ->
        AlertDialog(onDismissRequest = { selected = null }, confirmButton = { Button(onClick = {
            val text = if (filipino) animal.factFilipino else animal.factEnglish
            val locale = if (filipino) Locale.Builder().setLanguage("fil").setRegion("PH").build() else Locale.US
            val voice = tts
            val unavailable = if (filipino) {
                "Walang boses na naka-install para sa Filipino. Basahin natin nang sabay!"
            } else {
                "No voice is installed for this language. Let's read it together!"
            }
            val languageResult = voice?.setLanguage(locale)
            val spoke = voice != null && ttsReady &&
                hasInstalledVoice(voice, locale, isOnline(context)) &&
                languageResult != TextToSpeech.LANG_MISSING_DATA &&
                languageResult != TextToSpeech.LANG_NOT_SUPPORTED &&
                voice.speak(text, TextToSpeech.QUEUE_FLUSH, null, animal.badgeId) != TextToSpeech.ERROR
            if (!spoke) miloMessage = unavailable
        }) { Text(if (filipino) "Pakinggan" else "Listen") } }, dismissButton = { TextButton(onClick = { selected = null }) { Text(if (filipino) "Isara" else "Close") } },
            title = { Text(if (filipino) animal.nameFilipino else animal.nameEnglish) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Text(if (filipino) animal.habitatFilipino else animal.habitatEnglish, fontWeight = FontWeight.Bold); Text(if (filipino) animal.factFilipino else animal.factEnglish); Text(animal.signatureBehavior, style = MaterialTheme.typography.labelLarge) } })
    }
}

internal fun hasInstalledVoice(tts: TextToSpeech, locale: Locale, online: Boolean): Boolean {
    val voices = tts.voices ?: return true
    val exact = voices.firstOrNull {
        it.locale.language == locale.language &&
            (locale.country.isEmpty() || it.locale.country == locale.country)
    }
    val voice = exact ?: voices.firstOrNull { it.locale.language == locale.language } ?: return false
    if (voice.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) return false
    return !voice.isNetworkConnectionRequired || online
}

internal fun isOnline(context: Context): Boolean {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
    val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

internal data class SanctuaryResidentLayout(val left: Dp, val top: Dp, val size: Dp)

/**
 * T3.11: residents are laid out in the band between the top controls and the
 * treat bar, and sized from the smaller screen dimension. A percentage of the
 * full window put animals underneath the bar on 640x360dp or landscape.
 */
internal fun sanctuaryResidentLayout(
    anchor: HabitatAnchor,
    width: Dp,
    height: Dp,
    careBarHeight: Dp,
    topBarHeight: Dp = 96.dp,
    careBarBottomPadding: Dp = 74.dp,
    verticalGap: Dp = 8.dp,
): SanctuaryResidentLayout {
    val usableHeight = (height - topBarHeight - careBarHeight - careBarBottomPadding - verticalGap)
        .coerceAtLeast(80.dp)
    val size = (anchor.scale * minOf(width.value, height.value)).dp
        .coerceIn(72.dp, minOf(420.dp, usableHeight))
    val maxLeft = (width - size).coerceAtLeast(0.dp)
    val maxTop = (topBarHeight + usableHeight - size).coerceAtLeast(topBarHeight)
    val left = (width * anchor.x - size / 2f).coerceIn(0.dp, maxLeft)
    val top = (topBarHeight + usableHeight * anchor.y - size / 2f).coerceIn(topBarHeight, maxTop)
    return SanctuaryResidentLayout(left = left, top = top, size = size)
}

private fun atmosphereColor(period: SanctuaryTimePeriod) = when (period) {
    SanctuaryTimePeriod.MORNING_DAY -> Color.White.copy(alpha = .03f)
    SanctuaryTimePeriod.DUSK -> Color(0xFFFF9D45).copy(alpha = .18f)
    SanctuaryTimePeriod.NIGHT -> Color(0xFF17204F).copy(alpha = .40f)
}

@Composable private fun CareBar(selected: SanctuaryTreat?, filipino: Boolean, onSelect: (SanctuaryTreat) -> Unit, modifier: Modifier) {
    Surface(modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("sanctuary-care-bar"), RoundedCornerShape(22.dp), color = Color.White.copy(alpha = .92f)) {
        Column(Modifier.padding(10.dp)) {
            Text(if (filipino) "Pumili ng pagkain, saka i-tap ang hayop" else "Choose a treat, then tap an animal", fontWeight = FontWeight.Bold)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SanctuaryTreat.entries.forEach { treat -> FilterChip(selected == treat, { onSelect(treat) }, { Text(if (filipino) treat.labelFilipino else treat.labelEnglish) }) }
            }
        }
    }
}

/**
 * Badge ids map 1:1 onto bundled art: `bird_eagle` -> `animal_bird_eagle`
 * (H3). Resolution is by name because the drawables live in another module.
 */
@android.annotation.SuppressLint("DiscouragedApi")
internal fun residentDrawable(context: android.content.Context, badgeId: String): Int {
    val name = "animal_$badgeId"
    val id = context.resources.getIdentifier(name, "drawable", context.packageName)
    return if (id != 0) id else R.drawable.animal_philippine_crocodile
}

@Composable private fun ResidentAnimal(r: SanctuaryResident, reduced: Boolean, awake: Boolean, happy: Boolean, modifier: Modifier) {
    val transition = rememberInfiniteTransition(label = "animalIdle")
    val motion by transition.animateFloat(0f, if (reduced || !awake) 0f else if (happy) 9f else 4f, infiniteRepeatable(tween(if (happy) 260 else 1400), RepeatMode.Reverse), label = "idle")
    val context = androidx.compose.ui.platform.LocalContext.current
    val drawable = remember(r.species.badgeId) { residentDrawable(context, r.species.badgeId) }
    Box(modifier.graphicsLayer { translationY = motion; alpha = if (awake) 1f else .68f }.testTag("resident_${r.species.badgeId}")) {
        Image(painterResource(drawable), r.species.nameEnglish, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        if (happy) Text("♥", Modifier.align(Alignment.TopCenter), color = Color(0xFFE84A67), fontSize = 28.sp)
    }
}

@Composable private fun MiloResident(reduced: Boolean, modifier: Modifier, onPet: () -> Unit, onTap: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "miloIdle")
    val breath by transition.animateFloat(1f, if (reduced) 1f else 1.035f, infiniteRepeatable(tween(1200), RepeatMode.Reverse), label = "breathing")
    var drag by remember { mutableFloatStateOf(0f) }
    Image(painterResource(R.drawable.character_milo), "Milo. Tap to talk or gently swipe over his head to pet him.", modifier.graphicsLayer { scaleX = breath; scaleY = breath }.clickable(onClick = onTap).pointerInput(Unit) { detectDragGestures(onDragEnd = { if (drag > 28f) onPet(); drag = 0f }) { _, amount -> drag += kotlin.math.abs(amount.x) + kotlin.math.abs(amount.y) } }, contentScale = ContentScale.Fit)
}
