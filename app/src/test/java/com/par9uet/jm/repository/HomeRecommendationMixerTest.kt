package com.par9uet.jm.repository

import com.par9uet.jm.data.models.Comic
import com.par9uet.jm.data.models.HomeComicSwiperItem
import com.par9uet.jm.data.models.RecommendationFeedback
import com.par9uet.jm.data.models.ReadingPreferenceProfile
import com.par9uet.jm.data.models.recommendationTags
import com.google.gson.Gson
import com.par9uet.jm.retrofit.model.HomeSwiperComicListItemResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeRecommendationMixerTest {
    @Test
    fun interleavesSourcesAndDeduplicatesWithoutChangingSourceLists() {
        val categories = listOf(
            category("builtin_korean", 1..20),
            category("builtin_doujin", 21..40),
            category("builtin_single", 41..60),
            category("builtin_cosplay", 61..80),
        )
        val mixed = buildDiverseHomeCategory(categories)!!
        assertEquals(40, mixed.content.size)
        assertTrue(mixed.content.take(8).map { it.id }.toSet().size > 1)
        assertNotEquals((1..20).map(Int::toString), mixed.content.take(20).map { it.id })
        assertEquals(20, categories.first().content.size)
    }

    @Test
    fun emptySourcesDoNotCreateAnEmptyTab() {
        assertEquals(null, buildDiverseHomeCategory(emptyList()))
        assertEquals(null, buildDiverseHomeCategory(listOf(category("builtin_korean", emptyList()))))
    }

    @Test
    fun recommendationTagCountUsesEditedOrderAndSkipsExcludedOrRepeatedTags() {
        val profile = ReadingPreferenceProfile(
            orderedTags = listOf("edited-first", "REMOVED", " EDITED-FIRST ", "second", "third", "fourth", "fifth", "sixth"),
            excludedTags = setOf("removed"),
        )
        assertEquals(listOf("edited-first", "second", "third"), profile.recommendationTags())
        assertEquals(listOf("edited-first"), profile.copy(recommendationTagCount = 1).recommendationTags())
        assertEquals(
            listOf("edited-first", "second", "third", "fourth", "fifth"),
            profile.copy(recommendationTagCount = 5).recommendationTags(),
        )
        assertTrue(profile.copy(recommendationTagCount = 0).recommendationTags().isEmpty())
    }

    @Test
    fun legacyPreferenceKeepsDefaultCountAndRandomModeSurvivesBackupRoundTrip() {
        val gson = Gson()
        val legacy = gson.fromJson("""{"orderedTags":["edited"]}""", ReadingPreferenceProfile::class.java)
        val random = gson.fromJson(
            gson.toJson(legacy.copy(recommendationTagCount = 0)),
            ReadingPreferenceProfile::class.java,
        )
        assertEquals(3, legacy.recommendationTagCount)
        assertEquals(listOf("edited"), legacy.recommendationTags())
        assertEquals(0, random.recommendationTagCount)
        assertEquals(legacy.orderedTags, random.orderedTags)
    }

    @Test
    fun recommendationCountsDistinctMatchesBeforeConsideringTagWeights() {
        val ranked = rankPersonalizedTagResults(
            tagResults = listOf(
                "first" to listOf(comic(1, "first", " FIRST "), comic(4)),
                "second" to listOf(comic(2, "third"), comic(4)),
                "third" to listOf(comic(3)),
            ),
            tagWeights = mapOf("first" to 0.9f, "second" to 0.08f, "third" to 0.02f),
        )
        assertEquals(listOf(4, 2, 1, 3), ranked.map(Comic::id))
    }

    @Test
    fun feedbackTagsAreAddedToPreferenceWeightsAndDislikesReduceFavoriteTags() {
        val likedOnlyTag = calculateReadingPreferenceWeights(
            favoriteTagCounts = emptyMap(),
            feedback = mapOf(10 to RecommendationFeedback(10, 1, listOf("new-tag"))),
            preference = ReadingPreferenceProfile(orderedTags = listOf("new-tag")),
        )
        assertTrue(likedOnlyTag["new-tag"] == 1f)

        val afterDislike = calculateReadingPreferenceWeights(
            favoriteTagCounts = mapOf("disliked-tag" to 2, "other-tag" to 2),
            feedback = mapOf(11 to RecommendationFeedback(11, -1, listOf("disliked-tag"))),
            preference = ReadingPreferenceProfile(orderedTags = listOf("disliked-tag", "other-tag")),
        )
        assertTrue("disliked-tag" !in afterDislike)
        assertTrue(afterDislike["other-tag"] == 1f)
    }

    @Test
    fun personalizedTagResultsUseManualOrderAsRecommendationWeight() {
        val first = comic(1, "first")
        val second = comic(2, "second")
        val both = comic(3, "first", "second")

        val ranked = rankPersonalizedTagResults(
            tagResults = listOf(
                "first" to listOf(first, both),
                "second" to listOf(second, both),
            )
        )

        assertEquals(listOf(3, 1, 2), ranked.map { it.id })
        val reordered = rankPersonalizedTagResults(
            tagResults = listOf(
                "second" to listOf(second, both),
                "first" to listOf(first, both),
            )
        )
        assertEquals(listOf(3, 2, 1), reordered.map { it.id })
    }

    @Test
    fun personalizedTagResultsUseFavoriteShareBeforeTruncation() {
        val lowShareComic = comic(1, "low-share")
        val highShareComic = comic(2, "high-share")
        val ranked = rankPersonalizedTagResults(
            tagResults = listOf(
                "low-share" to listOf(lowShareComic),
                "high-share" to listOf(highShareComic),
            ),
            maxItems = 1,
            tagWeights = mapOf("low-share" to 0.2f, "high-share" to 0.8f),
        )

        assertEquals(listOf(2), ranked.map { it.id })
    }

    @Test
    fun persistedFavoriteTagSharesAreUsedUntilFreshCountsArrive() {
        val weights = calculateReadingPreferenceWeights(
            favoriteTagCounts = emptyMap(),
            feedback = emptyMap(),
            preference = ReadingPreferenceProfile(
                orderedTags = listOf("less-common", "most-common"),
                favoriteTagCounts = mapOf("less-common" to 20, "most-common" to 80),
            ),
        )

        assertTrue(weights.getValue("most-common") > weights.getValue("less-common"))
    }

    @Test
    fun roleRankingCombinesFavoritesAndPositiveFeedbackOnly() {
        val ranking = rankReadingPreferenceRoles(
            favoriteRoleCounts = mapOf("A" to 2, "B" to 1),
            feedback = mapOf(
                10 to RecommendationFeedback(10, 1, roles = listOf("A", "C")),
                11 to RecommendationFeedback(11, -1, roles = listOf("A", "D")),
            ),
        )

        assertEquals(listOf("A", "C", "B"), ranking.map { it.role })
        assertEquals(2, ranking.first().favoriteCount)
        assertEquals(1, ranking.first().likedCount)
        assertTrue(ranking.none { it.role == "D" })
    }

    @Test
    fun featuredWeeklyMonthlyStayPinnedAheadOfCustomOrder() {
        val weekly = homeCategory("builtin_week_hot", comic(1, "x")).copy(title = "本周热门")
        val monthly = homeCategory("builtin_month_hot", comic(2, "x")).copy(title = "本月热门")
        val featured = homeCategory("builtin_diverse", comic(3, "x")).copy(title = "精选推荐")
        val latest = homeCategory("builtin_latest", comic(4, "x")).copy(title = "最新上架")

        val ordered = organizeHomeCategories(
            categories = listOf(latest, featured, monthly, weekly),
            savedOrder = listOf("builtin_latest", "builtin_diverse"),
            personalizedEnabled = false,
            loggedIn = false,
        )

        assertEquals(
            listOf("builtin_diverse", "builtin_week_hot", "builtin_month_hot", "builtin_latest"),
            ordered.map { it.id },
        )
    }

    @Test
    fun enabledPersonalizedHomeUsesTagSearchResultsInsteadOfStaticFeaturedList() {
        val weekly = homeCategory("builtin_week_hot", comic(1, "popular")).copy(title = "本周热门")
        val monthly = homeCategory("builtin_month_hot", comic(2, "popular")).copy(title = "本月热门")
        val fixedFeatured = homeCategory("builtin_diverse", comic(3, "fixed")).copy(title = "精选推荐")
        val personalizedFeatured = homeCategory(
            "personalized_featured",
            comic(4, "preferred"),
        ).copy(title = "精选推荐")

        val ordered = organizeHomeCategories(
            categories = listOf(fixedFeatured, monthly, weekly, personalizedFeatured),
            savedOrder = emptyList(),
            personalizedEnabled = true,
            loggedIn = true,
        )

        assertEquals(
            listOf("personalized_featured", "builtin_week_hot", "builtin_month_hot"),
            ordered.take(3).map { it.id },
        )
        assertEquals(listOf(4), ordered[0].list.map { it.id })
        assertTrue(ordered.none { it.list.any { comic -> comic.id == 3 } })
    }

    @Test
    fun featuredRecommendationRemainsFirstWhenRemoteCategoriesAreMissing() {
        val ordered = organizeHomeCategories(
            categories = emptyList(),
            savedOrder = emptyList(),
            personalizedEnabled = true,
            loggedIn = true,
            waitingForPreferences = true,
        )

        assertEquals(listOf("personalized_featured"), ordered.map { it.id })
        assertEquals("精选推荐", ordered.first().title)
        assertTrue(ordered.first().list.isEmpty())
        assertTrue(ordered.first().isLoading)
    }

    @Test
    fun pendingPersonalizationShowcasesTheFirstAvailableHotList() {
        val weekly = homeCategory("builtin_week_hot", comic(10, "hot")).copy(title = "本周热门")
        val ordered = organizeHomeCategories(
            categories = listOf(weekly),
            savedOrder = emptyList(),
            personalizedEnabled = true,
            loggedIn = true,
            waitingForPreferences = true,
        )

        assertEquals(listOf("personalized_featured", "builtin_week_hot"), ordered.map { it.id })
        assertEquals(listOf(10), ordered.first().list.map { it.id })
        assertTrue(ordered.first().isLoading)
    }

    @Test
    fun emptyPersonalizedResponseKeepsGeneralFeaturedContentVisible() {
        val general = homeCategory("builtin_diverse", comic(42, "general")).copy(title = "精选推荐")
        val emptyPersonalized = homeCategory("personalized_featured").copy(title = "精选推荐")
        val ordered = organizeHomeCategories(
            categories = listOf(emptyPersonalized, general),
            savedOrder = emptyList(),
            personalizedEnabled = true,
            loggedIn = true,
        )

        assertEquals("personalized_featured", ordered.single().id)
        assertEquals(listOf(42), ordered.single().list.map { it.id })
        assertEquals(false, ordered.single().isLoading)
    }

    @Test
    fun removedTagsAreExcludedAndPriorityIsReflectedInWeightDistribution() {
        val weights = calculateReadingPreferenceWeights(
            favoriteTagCounts = mapOf("favored" to 5, "less" to 5, "removed" to 10),
            feedback = emptyMap(),
            preference = ReadingPreferenceProfile(
                orderedTags = listOf("less", "favored"),
                excludedTags = setOf("removed"),
            ),
        )

        assertEquals(false, weights.containsKey("removed"))
        assertTrue(weights.getValue("less") > weights.getValue("favored"))
        assertEquals(1f, weights.values.sum(), 0.001f)
    }

    private fun homeCategory(id: String, vararg comics: Comic) =
        HomeComicSwiperItem(id, id, comics.toList())

    private fun comic(id: Int, vararg tags: String) =
        Comic.create(id, "comic $id", emptyList()).copy(tagList = tags.toList())

    private fun category(id: String, ids: IntRange): HomeSwiperComicListItemResponse =
        category(id, ids.map(Int::toString))

    private fun category(id: String, ids: List<String>) =
        HomeSwiperComicListItemResponse(
            id, id, id, "builtin", "",
            ids.map { value ->
                HomeSwiperComicListItemResponse.ListItem(
                    id = value,
                    author = "",
                    description = null,
                    name = value,
                    image = "",
                    category = HomeSwiperComicListItemResponse.ListItem.Category(null, null),
                    category_sub = HomeSwiperComicListItemResponse.ListItem.Category(null, null),
                    liked = false,
                    is_favorite = false,
                    update_at = 0,
                )
            },
        )
}
