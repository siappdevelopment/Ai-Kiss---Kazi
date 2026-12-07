package com.ai.kiss.videomz.generator.repo

/**
 * Credit balance shown and checked by the create screens. There is no billing yet, so this is a
 * placeholder: 0 in release builds, a demo balance in debug builds (set by KissApp) so the
 * generation flow can be tried. Replace with the real balance once billing exists.
 */
object CreditsRepo {
    @Volatile
    var balance = 0
}
