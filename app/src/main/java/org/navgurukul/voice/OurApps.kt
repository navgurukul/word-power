package org.navgurukul.voice

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import java.security.MessageDigest

/**
 * NavGurukul's apps that can share the voice, and the SHA-256 of the certificates each is signed with (from its
 * assetlinks.json; the same list as SharedProgress). Only they are answered, and only they are asked.
 *
 * A new app joins by adding itself here, in every app that has this folder, and by naming the others under "queries"
 * in its manifest. Until the others are updated they refuse it, and it downloads its own copy: nothing breaks.
 */
internal object OurApps {
    val certificates: Map<String, Set<String>> = mapOf(
        "org.navgurukul.wordpower" to setOf(
            "916A611A33538994457EF1C0A24E3E27418A576F5B4748ACDED1EAAF2F95AC08",
            "64A36A9E75685CCEA506679E64E41AE6AC9532F699676EA0C00A2C2B113BB3A4",
            "378870314993ECB433D1A52284783775654567E2655DC2434BCD850FB37E00ED",
        ),
        "org.navgurukul.grammarpower" to setOf(
            "325C8D2980E2B20B569693E988A421A6531EBA15FF90A548C74ACE0EB0214F3D",
            "7D1DEB4206703F69E9ADEE992D6AEE03D7F9997AA25D6DCD53AE0CA1FAE39910",
            "BAF9ADD418E96C44770D2115126DE344ABBFDD738CDB2449F65E58C19D7A50ED",
        ),
    )

    /** Our other apps on this phone that offer the voice. Another app using one of our names is left out. */
    fun others(ctx: Context): List<String> = certificates.keys.filter { pkg ->
        pkg != ctx.packageName && offers(ctx, pkg) && trusted(ctx, pkg)
    }

    /** The voice address of [pkg] really is that app's: where an older version doesn't have it yet, any app could take it. */
    fun offers(ctx: Context, pkg: String): Boolean =
        ctx.packageManager.resolveContentProvider(pkg + VoiceProvider.SUFFIX, 0)?.packageName == pkg

    /** One of our apps, or an app signed with this app's own key (test builds made together). */
    fun trusted(ctx: Context, pkg: String?): Boolean {
        val known = certificates[pkg ?: return false] ?: return false
        if (ctx.packageManager.checkSignatures(ctx.packageName, pkg) == PackageManager.SIGNATURE_MATCH) return true
        return signedWith(ctx.packageManager, pkg, known)
    }

    // The older call on purpose: one way that works on every Android version we support.
    @SuppressLint("PackageManagerGetSignatures")
    @Suppress("DEPRECATION")
    fun signedWith(pm: PackageManager, pkg: String, known: Set<String>): Boolean {
        val found = runCatching { pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES).signatures }.getOrNull()
        return !found.isNullOrEmpty() && found.all { sha256(it.toByteArray()) in known }
    }

    fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02X".format(it) }
}
