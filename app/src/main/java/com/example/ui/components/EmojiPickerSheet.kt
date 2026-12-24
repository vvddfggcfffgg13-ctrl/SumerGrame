package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Fastfood
import androidx.compose.material.icons.rounded.Mood
import androidx.compose.material.icons.rounded.Nature
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.SumerTheme

enum class EmojiCategory(val labelRes: Int, val icon: ImageVector) {
    RECENT(R.string.emoji_cat_recent, Icons.Rounded.Schedule),
    SMILEYS(R.string.emoji_cat_smileys, Icons.Rounded.Mood),
    GESTURES(R.string.emoji_cat_gestures, Icons.Rounded.ThumbUp),
    NATURE(R.string.emoji_cat_nature, Icons.Rounded.Nature),
    FOOD(R.string.emoji_cat_food, Icons.Rounded.Fastfood),
    OBJECTS(R.string.emoji_cat_objects, Icons.Rounded.Category),
}

data class EmojiEntry(
    val glyph: String,
    val category: EmojiCategory,
    val keywords: String,
)

private fun e(glyph: String, category: EmojiCategory, keywords: String) =
    EmojiEntry(glyph = glyph, category = category, keywords = keywords)

/**
 * Curated native Android color emoji catalog with bilingual English & Arabic search keywords.
 * Uses the system color emoji renderer with zero proprietary font files.
 */
val SUMER_EMOJI_CATALOG: List<EmojiEntry> = listOf(
    // Smileys & Emotions
    e("😀", EmojiCategory.SMILEYS, "grin smile happy سعيد مبتسم ضحك"),
    e("😃", EmojiCategory.SMILEYS, "smile happy joy فرح سعيد"),
    e("😄", EmojiCategory.SMILEYS, "laugh smile happy سعيد ضاحك"),
    e("😁", EmojiCategory.SMILEYS, "beam grin happy ابتسامة"),
    e("😆", EmojiCategory.SMILEYS, "laugh lol funny مضحك ضحك"),
    e("😅", EmojiCategory.SMILEYS, "sweat smile relief إحراج"),
    e("🤣", EmojiCategory.SMILEYS, "rofl laugh funny ضحك شديد"),
    e("😂", EmojiCategory.SMILEYS, "tears joy laugh lol ضحك دموع"),
    e("🙂", EmojiCategory.SMILEYS, "slight smile ابتسامة هادئة"),
    e("🙃", EmojiCategory.SMILEYS, "upside down silly مقلوب"),
    e("😉", EmojiCategory.SMILEYS, "wink غمزة"),
    e("😊", EmojiCategory.SMILEYS, "blush warm happy خجل سعيد"),
    e("😇", EmojiCategory.SMILEYS, "angel innocent ملاك بريء"),
    e("🥰", EmojiCategory.SMILEYS, "love hearts adore حب قلوب"),
    e("😍", EmojiCategory.SMILEYS, "heart eyes love إعجاب حب"),
    e("🤩", EmojiCategory.SMILEYS, "star struck wow انبهار نجمة"),
    e("😘", EmojiCategory.SMILEYS, "kiss love قبلة حب"),
    e("😗", EmojiCategory.SMILEYS, "kiss قبلة"),
    e("😚", EmojiCategory.SMILEYS, "kiss blush قبلة"),
    e("😋", EmojiCategory.SMILEYS, "yum delicious لذيذ"),
    e("😛", EmojiCategory.SMILEYS, "tongue playful لسان"),
    e("😜", EmojiCategory.SMILEYS, "wink tongue مزاح"),
    e("🤪", EmojiCategory.SMILEYS, "zany crazy مجنون"),
    e("🤗", EmojiCategory.SMILEYS, "hug warm عناق حضن"),
    e("🤭", EmojiCategory.SMILEYS, "oops giggle خجل"),
    e("🤫", EmojiCategory.SMILEYS, "shush quiet سر هدوء"),
    e("🤔", EmojiCategory.SMILEYS, "think hmm تفكير"),
    e("🫡", EmojiCategory.SMILEYS, "salute respect تحية احترام"),
    e("😐", EmojiCategory.SMILEYS, "neutral محايد"),
    e("😑", EmojiCategory.SMILEYS, "blank expressionless بلا تعبير"),
    e("🙄", EmojiCategory.SMILEYS, "eye roll bored ملل"),
    e("😏", EmojiCategory.SMILEYS, "smirk مكر"),
    e("😌", EmojiCategory.SMILEYS, "relieved calm راحة هدوء"),
    e("😴", EmojiCategory.SMILEYS, "sleep tired نوم نعاس"),
    e("🥳", EmojiCategory.SMILEYS, "party celebrate حفلة احتفال"),
    e("😎", EmojiCategory.SMILEYS, "cool sunglasses رائع نظارة"),
    e("🤓", EmojiCategory.SMILEYS, "nerd smart ذكي"),
    e("🧐", EmojiCategory.SMILEYS, "inspect monocle تدقيق"),
    e("😕", EmojiCategory.SMILEYS, "confused حيرة"),
    e("😟", EmojiCategory.SMILEYS, "worried قلق"),
    e("😮", EmojiCategory.SMILEYS, "wow surprised دهشة"),
    e("😲", EmojiCategory.SMILEYS, "astonished صدمة"),
    e("😳", EmojiCategory.SMILEYS, "flushed embarrassed خجل"),
    e("🥺", EmojiCategory.SMILEYS, "pleading cute رجاء"),
    e("🥹", EmojiCategory.SMILEYS, "touched tears تأثر"),
    e("😢", EmojiCategory.SMILEYS, "cry sad حزين دمعة"),
    e("😭", EmojiCategory.SMILEYS, "sob cry بكاء حزن"),
    e("😤", EmojiCategory.SMILEYS, "triumph annoyed انزعاج"),
    e("😠", EmojiCategory.SMILEYS, "angry غضب"),
    e("😡", EmojiCategory.SMILEYS, "rage angry غضب شديد"),
    e("🤯", EmojiCategory.SMILEYS, "mind blown صدمة"),
    e("🥶", EmojiCategory.SMILEYS, "cold freeze برد"),
    e("🥵", EmojiCategory.SMILEYS, "hot sweat حر"),
    e("😱", EmojiCategory.SMILEYS, "scream fear خوف"),
    e("❤️", EmojiCategory.SMILEYS, "red heart love قلب حب"),
    e("🩷", EmojiCategory.SMILEYS, "pink heart قلب وردي"),
    e("🧡", EmojiCategory.SMILEYS, "orange heart قلب برتقالي"),
    e("💛", EmojiCategory.SMILEYS, "yellow heart قلب أصفر"),
    e("💚", EmojiCategory.SMILEYS, "green heart قلب أخضر"),
    e("💙", EmojiCategory.SMILEYS, "blue heart قلب أزرق"),
    e("💜", EmojiCategory.SMILEYS, "purple heart قلب بنفسجي"),
    e("🖤", EmojiCategory.SMILEYS, "black heart قلب أسود"),
    e("🤍", EmojiCategory.SMILEYS, "white heart قلب أبيض"),
    e("💔", EmojiCategory.SMILEYS, "broken heart قلب مكسور"),
    e("❣️", EmojiCategory.SMILEYS, "heart exclamation حب"),
    e("💞", EmojiCategory.SMILEYS, "revolving hearts قلوب"),
    e("💖", EmojiCategory.SMILEYS, "sparkling heart قلب لامع"),
    e("💯", EmojiCategory.SMILEYS, "hundred perfect ممتاز مئة"),
    e("🔥", EmojiCategory.SMILEYS, "fire hot lit نار رائع"),
    e("✨", EmojiCategory.SMILEYS, "sparkles shine بريق لمعان"),

    // Gestures & People
    e("👍", EmojiCategory.GESTURES, "thumbs up yes like موافق ممتاز"),
    e("👎", EmojiCategory.GESTURES, "thumbs down no غير موافق"),
    e("👏", EmojiCategory.GESTURES, "clap bravo تصفيق"),
    e("🙌", EmojiCategory.GESTURES, "praise celebrate تشجيع"),
    e("🤝", EmojiCategory.GESTURES, "handshake deal اتفاق مصافحة"),
    e("🙏", EmojiCategory.GESTURES, "please thanks pray شكراً دعاء"),
    e("💪", EmojiCategory.GESTURES, "strong muscle power قوة"),
    e("✌️", EmojiCategory.GESTURES, "peace victory سلام نصر"),
    e("🤞", EmojiCategory.GESTURES, "fingers crossed luck حظ"),
    e("🤟", EmojiCategory.GESTURES, "love you حب"),
    e("👌", EmojiCategory.GESTURES, "ok perfect تمام ممتاز"),
    e("🤌", EmojiCategory.GESTURES, "pinched fingers italian"),
    e("👋", EmojiCategory.GESTURES, "wave hello bye مرحباً سلام"),
    e("🫶", EmojiCategory.GESTURES, "heart hands love حب"),
    e("🫂", EmojiCategory.GESTURES, "hug people عناق"),
    e("✍️", EmojiCategory.GESTURES, "write كتابة"),
    e("🤳", EmojiCategory.GESTURES, "selfie سيلفي"),
    e("👀", EmojiCategory.GESTURES, "eyes look عيون نظر"),
    e("🧠", EmojiCategory.GESTURES, "brain mind عقل ذكاء"),
    e("🫶", EmojiCategory.GESTURES, "love hands قلب يد"),
    e("🫡", EmojiCategory.GESTURES, "salute تحية"),
    e("🤙", EmojiCategory.GESTURES, "call me اتصال"),
    e("👊", EmojiCategory.GESTURES, "fist bump قبضة"),
    e("✊", EmojiCategory.GESTURES, "raised fist قوة"),
    e("👆", EmojiCategory.GESTURES, "point up فوق"),
    e("👇", EmojiCategory.GESTURES, "point down تحت"),
    e("👉", EmojiCategory.GESTURES, "point right يمين"),
    e("👈", EmojiCategory.GESTURES, "point left يسار"),
    e("🎉", EmojiCategory.GESTURES, "party confetti احتفال"),
    e("🎊", EmojiCategory.GESTURES, "confetti celebration تهنئة"),
    e("🏆", EmojiCategory.GESTURES, "trophy win كأس فوز"),
    e("👑", EmojiCategory.GESTURES, "crown king تاج ملك"),

    // Nature & Weather
    e("🌹", EmojiCategory.NATURE, "rose flower وردة زهرة"),
    e("🌸", EmojiCategory.NATURE, "blossom flower زهرة"),
    e("🌷", EmojiCategory.NATURE, "tulip flower توليب"),
    e("🌻", EmojiCategory.NATURE, "sunflower شمس زهرة"),
    e("🌿", EmojiCategory.NATURE, "leaf herb ورقة نبات"),
    e("🍀", EmojiCategory.NATURE, "clover luck حظ"),
    e("🌴", EmojiCategory.NATURE, "palm tree نخلة"),
    e("🌵", EmojiCategory.NATURE, "cactus صبار"),
    e("☀️", EmojiCategory.NATURE, "sun bright شمس"),
    e("🌤️", EmojiCategory.NATURE, "sun cloud طقس"),
    e("🌙", EmojiCategory.NATURE, "moon crescent قمر هلال"),
    e("⭐", EmojiCategory.NATURE, "star نجمة"),
    e("🌟", EmojiCategory.NATURE, "glowing star نجمة لامعة"),
    e("⚡", EmojiCategory.NATURE, "lightning bolt برق طاقة"),
    e("🌈", EmojiCategory.NATURE, "rainbow قوس قزح"),
    e("❄️", EmojiCategory.NATURE, "snow ice ثلج"),
    e("💧", EmojiCategory.NATURE, "water drop ماء قطرة"),
    e("🌊", EmojiCategory.NATURE, "wave ocean بحر موجة"),
    e("🦋", EmojiCategory.NATURE, "butterfly فراشة"),
    e("🐱", EmojiCategory.NATURE, "cat قطة"),
    e("🐶", EmojiCategory.NATURE, "dog كلب"),
    e("🦁", EmojiCategory.NATURE, "lion أسد"),
    e("🦅", EmojiCategory.NATURE, "eagle نسر"),
    e("🕊️", EmojiCategory.NATURE, "dove peace حمامة سلام"),
    e("🌍", EmojiCategory.NATURE, "earth world عالم أرض"),
    e("🌌", EmojiCategory.NATURE, "galaxy night مجرة"),

    // Food & Drink
    e("☕", EmojiCategory.FOOD, "coffee cafe قهوة"),
    e("🍵", EmojiCategory.FOOD, "tea شاي"),
    e("🧃", EmojiCategory.FOOD, "juice عصير"),
    e("🧋", EmojiCategory.FOOD, "boba drink مشروب"),
    e("🥤", EmojiCategory.FOOD, "soda cup مشروب"),
    e("💧", EmojiCategory.FOOD, "water ماء"),
    e("🍕", EmojiCategory.FOOD, "pizza بيتزا"),
    e("🍔", EmojiCategory.FOOD, "burger برجر"),
    e("🍟", EmojiCategory.FOOD, "fries بطاطا"),
    e("🌮", EmojiCategory.FOOD, "taco تاكو"),
    e("🥙", EmojiCategory.FOOD, "shawarma wrap شاورما"),
    e("🍣", EmojiCategory.FOOD, "sushi سوشي"),
    e("🍜", EmojiCategory.FOOD, "noodles soup شوربة"),
    e("🥗", EmojiCategory.FOOD, "salad سلطة"),
    e("🍉", EmojiCategory.FOOD, "watermelon بطيخ"),
    e("🍓", EmojiCategory.FOOD, "strawberry فراولة"),
    e("🍎", EmojiCategory.FOOD, "apple تفاحة"),
    e("🍊", EmojiCategory.FOOD, "orange برتقال"),
    e("🍇", EmojiCategory.FOOD, "grapes عنب"),
    e("🍋", EmojiCategory.FOOD, "lemon ليمون"),
    e("🥑", EmojiCategory.FOOD, "avocado أفوكادو"),
    e("🍩", EmojiCategory.FOOD, "donut دونات"),
    e("🍪", EmojiCategory.FOOD, "cookie بسكويت"),
    e("🍰", EmojiCategory.FOOD, "cake كعك"),
    e("🎂", EmojiCategory.FOOD, "birthday cake عيد ميلاد"),
    e("🍫", EmojiCategory.FOOD, "chocolate شوكولاتة"),
    e("🍿", EmojiCategory.FOOD, "popcorn فشار"),
    e("🍯", EmojiCategory.FOOD, "honey عسل"),

    // Objects & Symbols
    e("💬", EmojiCategory.OBJECTS, "chat message رسالة محادثة"),
    e("📞", EmojiCategory.OBJECTS, "phone call اتصال مكالمة"),
    e("🎙️", EmojiCategory.OBJECTS, "mic voice صوت"),
    e("🎧", EmojiCategory.OBJECTS, "headphones music سماعة"),
    e("🎵", EmojiCategory.OBJECTS, "music note موسيقى"),
    e("🎶", EmojiCategory.OBJECTS, "music notes موسيقى"),
    e("📷", EmojiCategory.OBJECTS, "camera photo كاميرا صورة"),
    e("🎥", EmojiCategory.OBJECTS, "video movie فيديو"),
    e("📱", EmojiCategory.OBJECTS, "phone mobile هاتف"),
    e("💻", EmojiCategory.OBJECTS, "laptop computer حاسوب"),
    e("⌚", EmojiCategory.OBJECTS, "watch time ساعة"),
    e("⏰", EmojiCategory.OBJECTS, "alarm clock منبه"),
    e("🚀", EmojiCategory.OBJECTS, "rocket launch صاروخ انطلاق"),
    e("✈️", EmojiCategory.OBJECTS, "plane travel طائرة سفر"),
    e("🚗", EmojiCategory.OBJECTS, "car سيارة"),
    e("🏠", EmojiCategory.OBJECTS, "home house منزل بيت"),
    e("🎁", EmojiCategory.OBJECTS, "gift present هدية"),
    e("🎈", EmojiCategory.OBJECTS, "balloon بالون"),
    e("💎", EmojiCategory.OBJECTS, "diamond gem ألماس"),
    e("💡", EmojiCategory.OBJECTS, "idea light فكرة"),
    e("📚", EmojiCategory.OBJECTS, "books read كتب دراسة"),
    e("📝", EmojiCategory.OBJECTS, "note write ملاحظة"),
    e("📌", EmojiCategory.OBJECTS, "pin تثبيت"),
    e("🔒", EmojiCategory.OBJECTS, "lock privacy قفل أمان"),
    e("🔑", EmojiCategory.OBJECTS, "key مفتاح"),
    e("🛡️", EmojiCategory.OBJECTS, "shield protect حماية"),
    e("✅", EmojiCategory.OBJECTS, "check done صح تم"),
    e("❌", EmojiCategory.OBJECTS, "cross cancel خطأ"),
    e("⚠️", EmojiCategory.OBJECTS, "warning alert تحذير"),
    e("🔔", EmojiCategory.OBJECTS, "bell notification جرس إشعار"),
    e("⚽", EmojiCategory.OBJECTS, "football soccer كرة قدم"),
    e("🏀", EmojiCategory.OBJECTS, "basketball كرة سلة"),
    e("🎮", EmojiCategory.OBJECTS, "game gaming ألعاب"),
    e("🎨", EmojiCategory.OBJECTS, "art paint فن رسم"),
    e("🧩", EmojiCategory.OBJECTS, "puzzle لغز"),
).distinctBy { it.category to it.glyph }

/**
 * Pure search helper matching both English and Arabic emoji keywords.
 */
fun searchEmojiEntries(query: String): List<EmojiEntry> {
    val clean = query.trim().lowercase()
    if (clean.isEmpty()) return SUMER_EMOJI_CATALOG
    return SUMER_EMOJI_CATALOG
        .filter { it.keywords.lowercase().contains(clean) || it.glyph.contains(clean) }
        .distinctBy { it.glyph }
}

@Composable
fun EmojiPickerSheetContent(
    recentEmojis: List<String>,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = SumerTheme.glass
    var selectedTab by remember(recentEmojis.isNotEmpty()) {
        mutableIntStateOf(if (recentEmojis.isNotEmpty()) 0 else 1)
    }
    var searchQuery by remember { mutableStateOf("") }

    val displayedGlyphs = remember(selectedTab, searchQuery, recentEmojis) {
        if (searchQuery.isNotBlank()) {
            searchEmojiEntries(searchQuery).map { it.glyph }
        } else {
            val cat = EmojiCategory.entries[selectedTab]
            if (cat == EmojiCategory.RECENT) {
                recentEmojis
            } else {
                SUMER_EMOJI_CATALOG.filter { it.category == cat }.map { it.glyph }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .padding(bottom = 18.dp),
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
                Text(
                    text = stringResource(R.string.emoji_search_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.textTertiary,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = glass.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
            },
            trailingIcon = if (searchQuery.isNotEmpty()) {
                {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = glass.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            } else null,
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = glass.glassFill,
                unfocusedContainerColor = glass.glassFill,
                focusedBorderColor = glass.accent,
                unfocusedBorderColor = glass.glassBorder,
                focusedTextColor = glass.textPrimary,
                unfocusedTextColor = glass.textPrimary,
                cursorColor = glass.accent,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("emoji_search_input"),
        )

        Spacer(Modifier.height(10.dp))

        if (searchQuery.isBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(glass.surfaceMuted.copy(alpha = if (glass.isDark) 0.55f else 0.72f))
                    .border(0.75.dp, glass.glassBorder, RoundedCornerShape(16.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                EmojiCategory.entries.forEachIndexed { idx, cat ->
                    val active = selectedTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active) glass.accent.copy(alpha = 0.16f) else Color.Transparent)
                            .clickable { selectedTab = idx }
                            .testTag("emoji_cat_${cat.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = cat.icon,
                            contentDescription = stringResource(cat.labelRes),
                            tint = if (active) glass.accent else glass.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        if (displayedGlyphs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(
                        if (searchQuery.isNotBlank()) R.string.emoji_no_results else R.string.emoji_empty_recent
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.textSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 48.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp),
            ) {
                items(displayedGlyphs, key = { it }) { glyph ->
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(CircleShape)
                            .clickable { onPick(glyph) }
                            .testTag("emoji_item_$glyph"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = glyph, fontSize = 26.sp)
                    }
                }
            }
        }
    }
}
