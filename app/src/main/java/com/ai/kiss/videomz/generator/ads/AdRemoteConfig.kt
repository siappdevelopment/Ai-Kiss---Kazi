package com.ai.kiss.videomz.generator.ads

import android.content.Context
import com.ai.kiss.videomz.generator.BuildConfig
import org.json.JSONObject
import java.util.Locale

/** Every ad unit of the app, read from Firebase Remote Config (key "ad_remote_config") or from assets/ad_config*.json. */
data class AdRemoteConfig(
    val ads: Map<String, AdUnitConfig> = emptyMap(),
    /** "ads_show": the master switch. false = every ad of the app is off, whatever the units say. */
    val adsShow: Boolean = true,
    /** "Native_Ad_Label_Color": colour of the small "Ad" badge of every native ad (hex, with or without #). "" = layout colour. */
    val nativeAdLabelColor: String = "",
    /** "Native_Ad_Button_Color": colour of the CTA button of every native ad (hex, with or without #). "" = layout colour. */
    val nativeAdButtonColor: String = "",
    /**
     * Onboarding_Screen "Page1_Continue_Button" ... "Page4_Continue_Button": true = the Continue / Get Started button of that intro page is a
     * filled button, false = only its text. A page without its own key takes "Continue_Button", then true.
     */
    val onboardingContinueButtons: List<Boolean> = listOf(true, true, true, true),
    /** Onboarding_Screen "Fullscreen_After_Page": the full-screen native page comes after this many intro pages (0 to 4, default 3). */
    val onboardingFullscreenAfterPage: Int = 3,
    /** Onboarding_Screen "Pages": how many of the 4 intro pages are shown (1 to 4, default 4); the last one shown has the Get Started button. */
    val onboardingPages: Int = 4,
    /** "privacy_policy_url": the page Settings → Privacy policy opens (http / https). "" = the one in strings.xml. */
    val privacyPolicyUrl: String = "",
    /** "interads": "open" = the interstitial shows only when a counted screen opens, "back" = only when it is left (back). One of the two; default "open". */
    val interAds: String = "open",
    /** "inter_interval_by_day": the day of the install ("1", "2", ...) -> seconds that must pass after an interstitial before the next one; "default" for any other day. */
    val interIntervalByDay: Map<String, Int> = emptyMap(),
    /** "appopen_count_by_day": the day of the install ("1", "2", ...) -> how many return-to-app App Open ads that 24 hours may show; "default" for any other day. Empty = no limit. */
    val appOpenCountByDay: Map<String, Int> = emptyMap(),
    /**
     * "AI_Tools": tool id -> true / false, which AI tools the AI Tool tab shows (butt_enhancement, try_on_clothes_pro,
     * breast_expansion, lip_bite_expressions, red_lip_gloss, waist_slimming). Put it in "normal_user" / "paid_user" to choose per user type. A tool without a key is shown.
     */
    val aiTools: Map<String, Boolean> = emptyMap(),
    /** "reward_ad_id": the AdMob rewarded unit for Watch & Earn Coins. "" = Google's test unit. */
    val rewardAdId: String = "",
) {
    /** True when AI tool [id] may be shown to this user. */
    fun aiToolVisible(id: String): Boolean = aiTools[id] ?: true

    /** The gap in seconds between two interstitials on install day [day] (1 = the install day); 0 = no gap. */
    fun interGapSeconds(day: Int): Int = (interIntervalByDay[day.toString()] ?: interIntervalByDay["default"] ?: 0).coerceAtLeast(0)

    companion object {
        private const val FILE_NAME = "ad_config.json"

        /** True when the paid_user block is the one in use (a paid install, or "test_user_type": "paid"). The user events follow it. */
        @Volatile
        var userIsPaid: Boolean = false
            private set

        @Volatile
        private var instance: AdRemoteConfig? = null

        fun getInstance(): AdRemoteConfig = instance
            ?: throw IllegalStateException("AdRemoteConfig not initialized. Call initialize() first.")

        /** Debug and release both use the Remote Config [json] ("ad_remote_config"); the bundled asset is the fallback (no value, or bad JSON). */
        fun initialize(context: Context, json: String? = null) {
            synchronized(this) {
                instance = fromJsonOrAssets(context, json, FILE_NAME)
            }
        }

        fun initializeFromAssets(context: Context) {
            synchronized(this) {
                instance = fromAssets(context, FILE_NAME)
            }
        }

        fun isInitialized(): Boolean = instance != null

        fun reset() = synchronized(this) { instance = null }

        private fun fromAssets(context: Context, fileName: String): AdRemoteConfig =
            context.assets.open(fileName).use { parse(it.bufferedReader().readText()) }

        private fun fromJsonOrAssets(context: Context, json: String?, fileName: String): AdRemoteConfig {
            if (!json.isNullOrBlank()) {
                try {
                    return parse(json)
                } catch (_: Exception) {
                    // bad remote JSON: fall back to the asset
                }
            }
            return fromAssets(context, fileName)
        }

        // language / onboarding: the name in the config -> the unit name the code asks for
        private val LANGUAGE = mapOf(
            "Native_First_Open" to "1", "Native_First_Open_After_Tap" to "1_click",
            "Native_Next_Open" to "2", "Native_Next_Open_After_Tap" to "2_click",
        )
        private val LANGUAGE_SHORT = mapOf("Native" to listOf("1", "2"), "Native_After_Tap" to listOf("1_click", "2_click"))
        private val ONBOARDING_SHORT = mapOf(
            "Page1_Native" to listOf("1_1", "2_1"), "Page2_Native" to listOf("1_2", "2_2"), "Page3_Native" to listOf("1_3", "2_3"), "Page4_Native" to listOf("1_4", "2_4"),
            "Fullscreen_Native" to listOf("fullscreen_1_3", "fullscreen_2_3"),
        )
        private val ONBOARDING = mapOf(
            "Page1_Native_First_Open" to "1_1", "Page1_Native_Next_Open" to "2_1",
            "Page4_Native_First_Open" to "1_4", "Page4_Native_Next_Open" to "2_4",
            "Fullscreen_Native_First_Open" to "fullscreen_1_3", "Fullscreen_Native_Next_Open" to "fullscreen_2_3",
        )

        /**
         * ads_show, app_open, common_inter, common_native and All_Screen (one object per screen) are turned into the flat
         * unit map the code asks for. A unit without its own id takes the common one: common_native for native ads,
         * common_inter for interstitials, All_Screen.default for banners. A config without All_Screen is read as the old flat format.
         */
        /**
         * The config of the current user. The JSON has two full blocks, "normal_user" and "paid_user" (names are not case
         * sensitive): a paid user (the install came from an ad campaign, see InstallReferrerHelper) gets the "paid_user" block, everyone
         * else "normal_user". A block that lacks a key takes it from the other block, then from the keys outside both blocks.
         * A config with neither block (the old flat format) is used as it is. "test_user_type": "paid" / "normal" forces a type.
         */
        private fun forUser(root: JSONObject): JSONObject {
            fun block(name: String): JSONObject? = root.keys().asSequence().firstOrNull { it.equals(name, ignoreCase = true) }?.let { root.optJSONObject(it) }
            val normal = block("normal_user")
            val paidPart = block("paid_user")
            if (normal == null && paidPart == null) {
                userIsPaid = runCatching { com.ai.kiss.videomz.generator.ads.AdsPrefs.isPaidUser }.getOrDefault(false)
                return root
            }
            val paid = when (root.optString("test_user_type")) {
                "paid" -> true
                "normal" -> false
                else -> runCatching { com.ai.kiss.videomz.generator.ads.AdsPrefs.isPaidUser }.getOrDefault(false)
            }
            userIsPaid = paid
            val out = JSONObject()
            root.keys().forEach { k -> if (!k.equals("normal_user", true) && !k.equals("paid_user", true)) out.put(k, root.get(k)) }
            val first = if (paid) paidPart ?: normal else normal ?: paidPart
            val second = if (paid) normal else paidPart
            second?.let { merge(out, JSONObject(it.toString())) }
            first?.let { merge(out, JSONObject(it.toString())) }
            return out
        }

        private fun merge(into: JSONObject, from: JSONObject) {
            from.keys().forEach { k ->
                val v = from.get(k)
                val cur = into.opt(k)
                if (v is JSONObject && cur is JSONObject) merge(cur, v) else into.put(k, v)
            }
        }

        fun parse(json: String): AdRemoteConfig {
            val root = forUser(JSONObject(json))
            val map = LinkedHashMap<String, AdUnitConfig>()
            val screens = root.optJSONObject("All_Screen")
            if (screens == null) {
                root.keys().forEach { key -> root.optJSONObject(key)?.let { map[key] = readUnit(it) } }
                return AdRemoteConfig(map, aiTools = readAiTools(root))
            }
            val empty = AdUnitConfig(id = "", isEnable = false)
            // common_native / common_inter: just the ad id, no object ("" = off); an old object with id / isEnable is still read
            fun common(key: String): AdUnitConfig = when (val v = root.opt(key)) {
                is String -> AdUnitConfig(id = v, isEnable = v.isNotBlank())
                is JSONObject -> readUnit(v)
                else -> empty
            }
            val commonNative = common("common_native")
            val commonInter = common("common_inter")
            // the ids every screen shares, all at the top: common_banner, common_native
            // (an old All_Screen.Default_Ad_Ids object is still read for what the top does not say)
            val legacy = screens.optJSONObject("Default_Ad_Ids")?.let(::readUnit) ?: empty
            val default = AdUnitConfig(
                id = "", isEnable = true,
                bannerId = root.optString("common_banner", "").ifEmpty { legacy.bannerId },
                nativeId = commonNative.id.ifEmpty { legacy.nativeId },
            )

            // "app_open": just the ad id, no object ("" = off); an old object with id / isEnable is still read
            when (val ao = root.opt("app_open")) {
                is String -> map["open_resume"] = AdUnitConfig(id = ao, isEnable = ao.isNotBlank())
                is JSONObject -> map["open_resume"] = readUnit(ao)
            }
            map["inter_count"] = commonInter
            map["bottom_default"] = default

            fun native(o: JSONObject) = readUnit(o).let { it.copy(id = it.id.ifEmpty { commonNative.id }, isEnable = it.isEnable && commonNative.isEnable) }
            // a native ad of Language / Onboarding: simply true / false (common_native id), or an object with its own id
            fun nativeOf(v: Any?): AdUnitConfig? = when (v) {
                is Boolean -> AdUnitConfig(id = commonNative.id, isEnable = v && commonNative.isEnable)
                is JSONObject -> native(v)
                else -> null
            }
            // the full-screen onboarding ad keeps the UA check (shown only to non-organic users) unless Onboarding_Screen "Fullscreen_UA_Check" is false
            var fullscreenUaCheck = true
            fun AdUnitConfig.withUa(unit: String) = if (unit.startsWith("fullscreen")) copy(enableUaCheck = fullscreenUaCheck) else this
            fun inter(o: JSONObject) = readUnit(o).let { it.copy(id = it.id.ifEmpty { commonInter.id }) }
            fun banner(o: JSONObject) = readUnit(o).let {
                it.copy(id = it.id.ifEmpty { it.bannerId }.ifEmpty { default.bannerId })
            }

            // a tab's bottom ad: "type" (banner_adp / banner_coll / native_50 .. native_300 / native_coll / none), "isEnable" (default true), "banner_id" / "native_id" (empty = common)
            // refresh: "reloadEnable" + "reloadIntervalSeconds"; without them the ad never refreshes
            fun tabAd(o: JSONObject, defaultType: String): AdUnitConfig {
                val type = o.optString("type", "").lowercase(Locale.US).ifEmpty { defaultType }
                val b = banner(o)
                return b.copy(
                    isEnable = o.optBoolean("isEnable", true),
                    type = type,
                    nativeId = o.optString("native_id", "").ifEmpty { o.optString("Native_Id", "") },
                    reloadIntervalSeconds = if (type.startsWith("native") && !o.has("reloadIntervalSeconds")) 0 else b.reloadIntervalSeconds,
                )
            }
            screens.keys().forEach { name ->
                val o = screens.optJSONObject(name) ?: return@forEach
                when (name) {
                    "Default_Ad_Ids" -> {}
                    "Splash_Screen" -> {
                        // "isEnable": the on / off switch of the splash ad (the old name "Interstitial": true / false still works)
                        val splashOn = if (o.has("isEnable")) o.optBoolean("isEnable") else o.optBoolean("Interstitial", true)
                        // "Splash_Ad": which ad shows after the splash: "inter" (default), "app_open" or "none"; "AppOpen_Id" (empty = the top "app_open" id)
                        map["splash_ad"] = AdUnitConfig(id = "", isEnable = true, type = o.optString("Splash_Ad", "inter").lowercase(Locale.US))
                        val splashOpenId = o.optString("AppOpen_Id", "").ifEmpty { (root.opt("app_open") as? String).orEmpty() }
                        map["appopen_splash"] = AdUnitConfig(id = splashOpenId, isEnable = splashOn && splashOpenId.isNotBlank())
                        // "Interstitial_Id": "" (empty = common_inter). An object per ad ({ "isEnable", "id" }) under "Interstitial" still works.
                        when (val v = o.opt("Interstitial")) {
                            is JSONObject -> map["inter_splash"] = inter(v)
                            else -> map["inter_splash"] = AdUnitConfig(id = o.optString("Interstitial_Id", "").ifEmpty { commonInter.id }, isEnable = splashOn)
                        }
                        when (val v = o.opt("Banner")) {
                            is Boolean -> map["banner_splash"] = AdUnitConfig(
                                id = o.optString("Banner_Id", "").ifEmpty { default.bannerId }, isEnable = v,
                                type = o.optString("type", "").lowercase(Locale.US), // any banner type; empty = adaptive
                            )
                            is JSONObject -> map["banner_splash"] = banner(v)
                        }
                    }
                    "Home_Screen" -> {
                        map["banner_home"] = banner(o)
                        // "See_All_Interstitial": true / false (+ "_Id", empty = common_inter): the interstitial before a "See All" opens its list
                        map["inter_home_seeall"] = AdUnitConfig(id = o.optString("See_All_Interstitial_Id", "").ifEmpty { commonInter.id }, isEnable = o.optBoolean("See_All_Interstitial", false))
                        // "Earn_Interstitial": true / false (+ "_Id", empty = common_inter): the interstitial before the "Watch Ads" chip opens Watch & Earn
                        map["inter_home_earn"] = AdUnitConfig(id = o.optString("Earn_Interstitial_Id", "").ifEmpty { commonInter.id }, isEnable = o.optBoolean("Earn_Interstitial", false))
                    }
                    // Settings_Screen: "My_Work_Interstitial" / "Language_Interstitial" = true / false, the interstitial before that row opens its screen
                    // (plus "_Id", empty = common_inter); it follows the same ready / inter_interval_by_day gap as every other interstitial
                    "Settings_Screen" -> mapOf("My_Work_Interstitial" to "inter_setting_mywork", "Language_Interstitial" to "inter_setting_language").forEach { (k, unit) ->
                        map[unit] = AdUnitConfig(id = o.optString(k + "_Id", "").ifEmpty { commonInter.id }, isEnable = o.optBoolean(k, false))
                    }
                    // Generation_Screen (the progress screen): its bottom ad (type + isEnable) and "Result_Interstitial" true / false =
                    // the interstitial between 100% and the result (+ "Result_Interstitial_Id", empty = common_inter; default true)
                    "Generation_Screen" -> {
                        map[name] = readUnit(o)
                        map["inter_generation_done"] = AdUnitConfig(id = o.optString("Result_Interstitial_Id", "").ifEmpty { commonInter.id }, isEnable = o.optBoolean("Result_Interstitial", true))
                    }
                    // Result_Screen (the generated video / photo): "Back_Interstitial" true / false = interstitial when the back arrow is used;
                    // "Download_Ad": "reward" (rewarded ad), "inter" (interstitial) or "none" = the ad the user sees before Download starts
                    "Result_Screen" -> {
                        // its bottom ad: "type", "isEnable", "banner_id" / "native_id", "reloadEnable" / "reloadIntervalSeconds" like any screen;
                        // without "type" and "isEnable" the result keeps the bottom ad of Generation_Screen
                        if (o.has("type") || o.has("isEnable")) map[name] = readUnit(o)
                        map["inter_result_back"] = AdUnitConfig(id = o.optString("Back_Interstitial_Id", "").ifEmpty { commonInter.id }, isEnable = o.optBoolean("Back_Interstitial", false))
                        val kind = o.optString("Download_Ad", "none").trim().lowercase(Locale.US)
                        map["result_download"] = AdUnitConfig(id = "", isEnable = kind == "reward" || kind == "inter", type = kind)
                        map["inter_result_download"] = AdUnitConfig(id = o.optString("Download_Interstitial_Id", "").ifEmpty { commonInter.id }, isEnable = kind == "inter")
                    }
                    // Face_Check_Screen (the "Checking photo" sheet after a photo is picked): its bottom native ad (type + isEnable + native_id)
                    // and "Wait_Seconds" = how long the sheet stays at least (default 3)
                    "Face_Check_Screen" -> {
                        map[name] = readUnit(o)
                        map["face_check_wait"] = AdUnitConfig(id = "", isEnable = true, everyCount = o.optInt("Wait_Seconds", 3).coerceIn(0, 10))
                    }
                    // Exit_Dialog: "isEnable" = ask before the app closes, "Native" = the big native ad inside it (+ "Native_Id", empty = common_native)
                    "Exit_Dialog" -> {
                        map["exit_dialog"] = AdUnitConfig(id = "", isEnable = o.optBoolean("isEnable", true))
                        map["exit_native"] = AdUnitConfig(
                            id = o.optString("Native_Id", "").ifEmpty { commonNative.id },
                            isEnable = o.optBoolean("Native", true) && commonNative.isEnable, type = "native_300"
                        )
                    }
                    "Language_Selection_Screen" -> {
                        // "type": native_50 / native_100 / native_200 / native_300 = the layout of the Language screen ad (default native_300)
                        map["language_type"] = AdUnitConfig(id = "", isEnable = true, type = o.optString("type", "").lowercase(Locale.US))
                        // the Language screen of Settings has no object of its own: its bottom ad is this one ("type" + the "Native" on / off)
                        map[name] = AdUnitConfig(id = "", isEnable = o.optBoolean("Native", true), type = o.optString("type", "").lowercase(Locale.US).ifEmpty { "native_300" })
                        // Native / Native_After_Tap: true / false plus _Id (empty = common_native); one setting covers first and next open
                        // (the old { "type", "isEnable" } switch and the four ..._First_Open / ..._Next_Open names still work)
                        LANGUAGE_SHORT.forEach { (k, units) ->
                            if (o.has(k)) {
                                // flat: "Native": true plus "Native_Id": "" (empty = common_native); an object per ad still works
                                val v = o.opt(k)
                                val cfg = if (v is Boolean) AdUnitConfig(id = o.optString(k + "_Id", "").ifEmpty { commonNative.id }, isEnable = v && commonNative.isEnable) else nativeOf(v)
                                cfg?.let { c -> units.forEach { unit -> map["native_language_$unit"] = c } }
                            }
                        }
                        LANGUAGE.forEach { (k, unit) -> nativeOf(if (o.has("isEnable")) o.optBoolean("isEnable") else o.opt(k))?.let { map.putIfAbsent("native_language_$unit", it) } }
                        // "Language_Button_Interstitial": true / false (+ "_Id", empty = common_inter): the interstitial when the first-run Continue button is tapped
                        map["inter_language_button"] = AdUnitConfig(id = o.optString("Language_Button_Interstitial_Id", "").ifEmpty { commonInter.id }, isEnable = o.optBoolean("Language_Button_Interstitial", false))
                    }
                    "Onboarding_Screen" -> {
                        fullscreenUaCheck = o.optBoolean("Fullscreen_UA_Check", true)
                        // "Page1_Type" ... "Page4_Type" = the native layout of the ad of that page (native_50 / native_100 / native_200 / native_300, default native_300)
                        for (n in 1..4) {
                            val t = o.optString("Page${n}_Type", "").lowercase(Locale.US)
                            map["onboarding_type_$n"] = AdUnitConfig(id = "", isEnable = true, type = t)
                        }
                        // Page1_Native / Page4_Native / Fullscreen_Native: one switch (and one _Id) each for the first-open and the next-open ad
                        // (the old six names, ..._First_Open / ..._Next_Open, still work)
                        ONBOARDING_SHORT.forEach { (k, units) ->
                            if (o.has(k)) {
                                // flat: "Page1_Native": true plus "Page1_Native_Id": "" (empty = common_native); an object per ad still works
                                val v = o.opt(k)
                                val cfg = if (v is Boolean) AdUnitConfig(id = o.optString(k + "_Id", "").ifEmpty { commonNative.id }, isEnable = v && commonNative.isEnable) else nativeOf(v)
                                cfg?.let { c -> units.forEach { unit -> map["native_onboarding_$unit"] = c.withUa(unit) } }
                            }
                        }
                        ONBOARDING.forEach { (k, unit) -> nativeOf(o.opt(k))?.let { map["native_onboarding_$unit"] = it.withUa(unit) } }
                        // the interstitial after the last Get Started: "Get_Started_Interstitial": true / false and its own _Id (empty = common_inter)
                        if (o.has("Get_Started_Interstitial")) {
                            map["inter_onboarding"] = AdUnitConfig(
                                id = o.optString("Get_Started_Interstitial_Id", "").ifEmpty { commonInter.id },
                                isEnable = o.optBoolean("Get_Started_Interstitial", false),
                            )
                        }
                    }
                    // the bottom ad of one tab of the main bar, each with its own "type" / switch / id; a missing block = no ad on that tab
                    "Reels_Tab" -> map["banner_reels"] = tabAd(o, "banner_adp")
                    "AI_Tools_Tab" -> map["native_ai_tools"] = tabAd(o, "native_coll")
                    "Settings_Tab" -> map["native_settings"] = tabAd(o, "native_coll")
                    "Verify_Screen" -> {
                        map[name] = readUnit(o) // its bottom ad (type + isEnable)
                        // "Back_Interstitial" (the back arrow / back key) and "Save_Interstitial" (Save Account): true / false plus _Id (empty = common_inter)
                        mapOf("Back_Interstitial" to "inter_verify_back", "Save_Interstitial" to "inter_verify_save").forEach { (k, unit) ->
                            map[unit] = AdUnitConfig(id = o.optString(k + "_Id", "").ifEmpty { commonInter.id }, isEnable = o.optBoolean(k, false))
                        }
                    }
                    else -> map[name] = readUnit(o) // every other screen: its bottom ad (type + isEnable), looked up by BaseActivity with the screen name
                }
            }
            return AdRemoteConfig(
                map, root.optBoolean("ads_show", true),
                root.optString("Native_Ad_Label_Color", ""), root.optString("Native_Ad_Button_Color", ""),
                screens?.optJSONObject("Onboarding_Screen").let { ob ->
                    val all = ob?.optBoolean("Continue_Button", true) ?: true
                    (1..4).map { n -> ob?.optBoolean("Page${n}_Continue_Button", all) ?: true }
                },
                (screens?.optJSONObject("Onboarding_Screen")?.optInt("Fullscreen_After_Page", 3) ?: 3).coerceIn(0, 4),
                (screens?.optJSONObject("Onboarding_Screen")?.optInt("Pages", 4) ?: 4).coerceIn(1, 4),
                root.optString("privacy_policy_url", "").trim(),
                root.optString("interads", "open").trim().lowercase().takeIf { it == "back" } ?: "open",
                root.optJSONObject("inter_interval_by_day")?.let { o -> o.keys().asSequence().associateWith { o.optInt(it, 0) } } ?: emptyMap(),
                root.optJSONObject("appopen_count_by_day")?.let { o -> o.keys().asSequence().associateWith { o.optInt(it, 0) } } ?: emptyMap(),
                readAiTools(root),
                root.optString("reward_ad_id", "").trim(),
            )
        }

        private fun readAiTools(root: JSONObject): Map<String, Boolean> =
            root.optJSONObject("AI_Tools")?.let { o -> o.keys().asSequence().associateWith { o.optBoolean(it, true) } } ?: emptyMap()

        fun unitToJson(c: AdUnitConfig): String = JSONObject().apply {
            put("id", c.id)
            put("isEnable", c.isEnable)
            put("enable_ua_check", c.enableUaCheck)
            put("every_count", c.everyCount)
            c.reloadIntervalSeconds?.let { put("reloadIntervalSeconds", it) }
            if (c.type.isNotEmpty()) put("type", c.type)
            if (c.bannerId.isNotEmpty()) put("banner_id", c.bannerId)
            if (c.nativeId.isNotEmpty()) put("native_id", c.nativeId)
            if (c.adsShow.isNotEmpty()) put("ads_show", c.adsShow)
        }.toString()

        private fun readUnit(o: JSONObject): AdUnitConfig {
            return AdUnitConfig(
                id = o.optString("id", ""),
                isEnable = o.optBoolean("isEnable", false),
                enableUaCheck = o.optBoolean("enable_ua_check", false),
                everyCount = o.optInt("every_count", 5),
                // "reloadEnable": false turns the refresh off (0 seconds), true / missing keeps "reloadIntervalSeconds"
                reloadIntervalSeconds = if (!o.optBoolean("reloadEnable", true)) 0 else if (o.has("reloadIntervalSeconds")) o.optInt("reloadIntervalSeconds") else null,
                type = o.optString("type", "").lowercase(Locale.US),
                bannerId = o.optString("banner_id", ""),
                nativeId = o.optString("native_id", ""),
                // a unit's "ads_show" is a string ("load" / "preload"); the root "ads_show" master switch is a boolean and is read elsewhere
                adsShow = o.opt("ads_show").let { if (it is String) it.trim().lowercase(Locale.US) else "" },
            )
        }
    }

    private fun getAdUnit(key: String): AdUnitConfig {
        if (!adsShow) return AdUnitConfig(id = "", isEnable = false) // master switch off: no ad anywhere
        val unit = ads[key]
        if (unit == null) {
            return AdUnitConfig(id = "", isEnable = false)
        }
        return unit
    }

    val inter_splash: AdUnitConfig
        get() = getAdUnit("inter_splash")

    /** Interstitial shown on every 5th screen opened after MainActivity (see AdsManager.onScreenOpened). */
    /** Interstitial after the last "Get Started" of the onboarding. */
    val inter_onboarding: AdUnitConfig
        get() = getAdUnit("inter_onboarding")

    val inter_count: AdUnitConfig
        get() = getAdUnit("inter_count")

    /** The bottom ad of one screen: every screen has its own object (banner_<screen> or native_<screen>) in the config. */
    fun unit(key: String): AdUnitConfig = getAdUnit(key)

    val banner_splash: AdUnitConfig
        get() = getAdUnit("banner_splash")

    val open_resume: AdUnitConfig
        get() = getAdUnit("open_resume")

    val native_language_1: AdUnitConfig
        get() = getAdUnit("native_language_1")

    val native_language_1_click: AdUnitConfig
        get() = getAdUnit("native_language_1_click")

    val native_language_2: AdUnitConfig
        get() = getAdUnit("native_language_2")

    val native_language_2_click: AdUnitConfig
        get() = getAdUnit("native_language_2_click")

    val native_onboarding_1_1: AdUnitConfig
        get() = getAdUnit("native_onboarding_1_1")

    val native_onboarding_2_1: AdUnitConfig
        get() = getAdUnit("native_onboarding_2_1")

    val native_onboarding_1_2: AdUnitConfig
        get() = getAdUnit("native_onboarding_1_2")

    val native_onboarding_2_2: AdUnitConfig
        get() = getAdUnit("native_onboarding_2_2")

    val native_onboarding_1_3: AdUnitConfig
        get() = getAdUnit("native_onboarding_1_3")

    val native_onboarding_2_3: AdUnitConfig
        get() = getAdUnit("native_onboarding_2_3")

    val native_onboarding_1_4: AdUnitConfig
        get() = getAdUnit("native_onboarding_1_4")

    val native_onboarding_2_4: AdUnitConfig
        get() = getAdUnit("native_onboarding_2_4")

    val native_onboarding_fullscreen_1_3: AdUnitConfig
        get() = getAdUnit("native_onboarding_fullscreen_1_3")

    val native_onboarding_fullscreen_2_3: AdUnitConfig
        get() = getAdUnit("native_onboarding_fullscreen_2_3")


    /** Exit_Dialog "isEnable": ask before leaving the app. Independent of the ads master switch; on when the config has no Exit_Dialog. */
    val exitDialogEnabled: Boolean
        get() = ads["exit_dialog"]?.isEnable ?: true

    /** Face_Check_Screen "Wait_Seconds": the least time the "Checking photo" sheet stays open (3 when the config does not say). */
    val faceCheckSeconds: Int
        get() = ads["face_check_wait"]?.everyCount ?: 3

    /** Generation_Screen "Result_Interstitial": the interstitial between 100% and the result. On when the config does not say. */
    val generationDoneInter: Boolean
        get() = adsShow && (ads["inter_generation_done"]?.isEnable ?: true)

    /** Result_Screen "Download_Ad": "reward", "inter" or "none" (also when the config has none, or the ads master switch is off). */
    val resultDownloadAd: String
        get() = if (adsShow) ads["result_download"]?.takeIf { it.isEnable }?.type ?: "none" else "none"

    /** The 300dp native ad of the exit dialog (Exit_Dialog "Native"); off when the config has none. */
    val exit_native: AdUnitConfig
        get() = getAdUnit("exit_native")

    val banner_home: AdUnitConfig
        get() = getAdUnit("banner_home")

}
