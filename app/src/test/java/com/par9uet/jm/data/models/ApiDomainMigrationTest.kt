package com.par9uet.jm.data.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiDomainMigrationTest {
    @Test
    fun saved126DomainsRemainAvailableBeforeNewDefaults() {
        val savedDomains = listOf(
            "https://www.cdnhth.club",
            "https://www.cdnmhwscc.vip/",
            "https://www.jmapiproxyxxx.vip",
            "https://www.cdngwc.net/",
        )
        assertEquals(
            listOf(
                "https://www.cdnhth.club",
                "https://www.cdnmhwscc.vip",
                "https://www.jmapiproxyxxx.vip",
                "https://www.cdngwc.net",
                "https://www.cdngwc.club",
                "https://www.cdngwc.cc",
                "https://www.cdnhjk.net",
            ),
            mergeComicApiDomains(savedDomains),
        )
        assertEquals(CURRENT_COMIC_API_DOMAINS, mergeComicApiDomains(emptyList()))
        assertEquals(
            listOf(
                "https://www.cdnhth.club",
                "https://www.cdnmhwscc.vip",
                "https://www.jmapiproxyxxx.vip",
                "https://www.cdnxxx-proxy.xyz",
                "https://www.jmeadpoolcdn.life",
            ),
            PREVIOUS_RELEASE_COMIC_API_DOMAINS,
        )
    }

    @Test
    fun automaticRoutingUsesMeasuredOrderBeforeFallbackDomains() {
        val setting = LocalSetting(
            api = "https://www.cdngwc.net",
            apiAutoRoutingEnabled = true,
            apiAutoRouteOrder = listOf("https://www.cdngwc.cc", "https://www.cdngwc.club"),
            apiAutoUnavailableDomains = listOf("https://www.cdngwc.net"),
        )

        val routes = apiDomainsForRouting(setting)

        assertEquals("https://www.cdngwc.cc", routes.first())
        assertEquals("https://www.cdngwc.club", routes[1])
        assertTrue(routes.contains("https://www.cdngwc.net"))
        assertTrue(routes.last() == "https://www.cdngwc.net")
        assertEquals(routes.size, routes.distinct().size)
    }

    @Test
    fun manualRoutingOnlyUsesSelectedDomainsInSelectionOrder() {
        val selected = listOf("https://www.cdngwc.club", "https://www.cdngwc.cc")
        val setting = LocalSetting(
            api = selected.first(),
            apiAutoRoutingEnabled = false,
            apiManualSelectedDomains = selected,
        )

        assertEquals(selected, apiDomainsForRouting(setting))
    }
}
