package com.rayxe.rayai.control

/**
 * Name aliases for installed Android launcher apps.
 *
 * This class only ranks apps the PackageManager has already exposed through the
 * launcher-intent query. It does not enumerate hidden packages or bypass Android visibility.
 */
object RayAppAliases {
    private data class Profile(val names: Set<String>, val packages: List<String>)

    private val profiles = listOf(
        Profile(setOf("tiktok", "tiktoklite", "ติ๊กต็อก", "ติ๊กต๊อก", "ติ๊กตอก"), listOf(
            "com.zhiliaoapp.musically", "com.zhiliaoapp.musically.go", "com.ss.android.ugc.trill"
        )),
        Profile(setOf("youtube", "ยูทูบ", "ยูทูป"), listOf("com.google.android.youtube")),
        Profile(setOf("youtubemusic", "youtube music", "ยูทูบมิวสิก"), listOf("com.google.android.apps.youtube.music")),
        Profile(setOf("instagram", "ไอจี", "อินสตาแกรม"), listOf("com.instagram.android")),
        Profile(setOf("facebook", "เฟซบุ๊ก", "เฟสบุ๊ค"), listOf("com.facebook.katana")),
        Profile(setOf("messenger", "เมสเซนเจอร์"), listOf("com.facebook.orca")),
        Profile(setOf("line", "ไลน์"), listOf("jp.naver.line.android", "com.linecorp.linelite")),
        Profile(setOf("discord", "ดิสคอร์ด"), listOf("com.discord")),
        Profile(setOf("roblox", "โรบล็อกซ์"), listOf("com.roblox.client")),
        Profile(setOf("spotify", "สปอติฟาย"), listOf("com.spotify.music")),
        Profile(setOf("chrome", "โครม", "google chrome"), listOf("com.android.chrome")),
        Profile(setOf("gmail", "จีเมล"), listOf("com.google.android.gm")),
        Profile(setOf("maps", "google maps", "แผนที่", "กูเกิลแมป"), listOf("com.google.android.apps.maps")),
        Profile(setOf("netflix", "เน็ตฟลิกซ์"), listOf("com.netflix.mediaclient")),
        Profile(setOf("minecraft", "มายคราฟ"), listOf("com.mojang.minecraftpe")),
        Profile(setOf("mobilelegends", "mobile legends", "mlbb", "โมบายเลเจนด์"), listOf("com.mobile.legends")),
        Profile(setOf("freefire", "free fire", "ฟีฟาย"), listOf("com.dts.freefireth", "com.dts.freefiremax")),
        Profile(setOf("pubg", "pubgmobile", "pubg mobile", "พับจี"), listOf("com.tencent.ig", "com.pubg.imobile")),
        Profile(setOf("x", "twitter", "ทวิตเตอร์", "เอ็กซ์"), listOf("com.twitter.android")),
        Profile(setOf("telegram", "เทเลแกรม"), listOf("org.telegram.messenger")),
        Profile(setOf("whatsapp", "วอตส์แอป"), listOf("com.whatsapp"))
    )

    fun normalize(value: String): String =
        value.lowercase().replace(Regex("[^\\p{L}\\p{N}]"), "")

    fun packagesFor(query: String): List<String> {
        val token = normalize(query)
        return profiles.firstOrNull { profile -> profile.names.any { normalize(it) == token } }
            ?.packages.orEmpty()
    }

    fun score(query: String, label: String, packageName: String): Int {
        val requested = normalize(query)
        val normalizedLabel = normalize(label)
        val normalizedPackage = packageName.lowercase()
        if (requested.isBlank() || normalizedLabel.isBlank()) return 0

        val profile = profiles.firstOrNull { item -> item.names.any { normalize(it) == requested } }
        val nameAliases = profile?.names.orEmpty().map(::normalize)
        val packageAliases = profile?.packages.orEmpty()

        return when {
            normalizedLabel == requested -> 140
            normalizedPackage == query.trim().lowercase() -> 135
            packageAliases.any { normalizedPackage == it } -> 130
            nameAliases.any { normalizedLabel == it } -> 125
            normalizedLabel.contains(requested) && requested.length >= 3 -> 110
            nameAliases.any { normalizedLabel.contains(it) && it.length >= 3 } -> 100
            requested.contains(normalizedLabel) && normalizedLabel.length >= 4 -> 90
            normalizedPackage.contains(requested) -> 80
            isNearMatch(requested, normalizedLabel) -> 60
            nameAliases.any { isNearMatch(it, normalizedLabel) } -> 55
            else -> 0
        }
    }

    private fun isNearMatch(first: String, second: String): Boolean {
        if (first.length < 5 || second.length < 5) return false
        if (kotlin.math.abs(first.length - second.length) > 1) return false
        var previous = IntArray(second.length + 1) { it }
        var current = IntArray(second.length + 1)
        for (i in first.indices) {
            current[0] = i + 1
            var rowMinimum = current[0]
            for (j in second.indices) {
                val cost = if (first[i] == second[j]) 0 else 1
                current[j + 1] = minOf(
                    current[j] + 1,
                    previous[j + 1] + 1,
                    previous[j] + cost
                )
                rowMinimum = minOf(rowMinimum, current[j + 1])
            }
            if (rowMinimum > 1) return false
            val swap = previous
            previous = current
            current = swap
        }
        return previous[second.length] <= 1
    }
}
