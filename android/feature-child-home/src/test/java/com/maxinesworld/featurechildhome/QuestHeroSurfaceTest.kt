package com.maxinesworld.featurechildhome

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Guards the portrait/wide visual contract without relying on screenshot colours. */
class QuestHeroSurfaceTest {
    @Test
    fun bothQuestBranchesUseTheR01HeroSurface() {
        val home = File("src/main/java/com/maxinesworld/featurechildhome")
        assertTrue("Run from the feature-child-home module", home.isDirectory)
        home.walkTopDown().filter { it.extension == "kt" }.forEach { source ->
            assertFalse("${source.name} still calls MaxinesQuestCardSurface", 
                Regex("\\bMaxinesQuestCardSurface\\s*\\(").containsMatchIn(source.readText()))
        }
        val quest = File(home, "TodayQuestCard.kt").readText()
        assertTrue("Shared quest content must use HeroCard", quest.contains("HeroCard("))
        val portrait = quest.substringAfter("internal fun TodayQuestCard(").substringBefore("/**")
        assertTrue("Portrait must share the wide HeroCard content contract",
            portrait.contains("WideTodayQuestCard("))
    }
}
