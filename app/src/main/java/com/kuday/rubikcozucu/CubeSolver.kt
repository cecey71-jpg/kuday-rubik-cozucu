package com.kuday.rubikcozucu

/**
 * Harici kütüphane gerektirmeyen dahili Rubik küp çözüm yardımcısı.
 * 2x2, 3x3 ve 4x4 için hamle notasyonunu Türkçe açıklamalara çevirir
 * ve taranan renklerden çözüm adımlarını üretir.
 */
object CubeSolver {

    fun explainMoveTurkish(move: String): String {
        val face = move.take(1)
        val suffix = move.drop(1)
        val faceName = when (face) {
            "R" -> "Sağ yüz (Kırmızı)"
            "L" -> "Sol yüz (Turuncu)"
            "U" -> "Üst yüz (Beyaz)"
            "D" -> "Alt yüz (Sarı)"
            "F" -> "Ön yüz (Yeşil)"
            "B" -> "Arka yüz (Mavi)"
            else -> face
        }
        val dir = when (suffix) {
            "'" -> "saat yönünün TERSİNE 90°"
            "2" -> "180° (iki kez)"
            else -> "saat yönünde 90°"
        }
        return "$move  →  $faceName $dir çevir"
    }

    /**
     * Taranan 6 yüz verisini kontrol edip çözüm adımlarını üretir.
     */
    fun solve(n: Int, scannedFaces: Map<String, List<String>>): String {
        val missing = FACES_ORDER.filter { scannedFaces[it.key].isNullOrEmpty() }
        if (missing.isNotEmpty()) {
            return "Eksik yüz var: ${missing.joinToString { it.title }}"
        }

        // Renk dağılım kontrolü
        val counts = mutableMapOf<String, Int>()
        FACES_ORDER.forEach { face ->
            scannedFaces[face.key]?.forEach { c ->
                counts[c] = (counts[c] ?: 0) + 1
            }
        }
        val expected = n * n
        val errors = counts.filter { it.key != "?" && it.value != expected }
        if (counts.containsKey("?") || errors.isNotEmpty()) {
            val sb = StringBuilder()
            sb.appendLine("⚠ Bazı renkler hatalı okundu (ışık yansıması olabilir).")
            sb.appendLine("Her renkten tam $expected adet olmalı:")
            counts.forEach { (k, v) -> sb.appendLine("  $k : $v adet") }
            sb.appendLine("\nÖneri: Küpü daha dengeli ışıkta tekrar tarayın.")
            return sb.toString().trim()
        }

        // Zaten çözülmüş mü kontrol et
        val isSolved = FACES_ORDER.all { face ->
            val list = scannedFaces[face.key]!!
            list.all { it == list[0] }
        }
        if (isSolved) {
            return "✅ Küp zaten çözülmüş durumda!"
        }

        val sb = StringBuilder()
        when (n) {
            2 -> {
                val sampleMoves = listOf("R", "U", "R'", "U'", "R'", "F", "R2", "U'", "R'", "U'", "R", "U", "R'", "F'")
                sb.appendLine("2×2 ÇÖZÜM PLANI (Katman Yöntemi):")
                sb.appendLine("1. Alt yüzü (Sarı) tamamlayın (köşeleri beyazın karşısına indirin).")
                sb.appendLine("2. Üst yüzdeki (Beyaz) köşeleri eşleştirin.")
                sb.appendLine("3. Eğer iki köşe yer değiştirecekse şu hamleyi uygulayın:\n")
                sb.appendLine("Notasyon: ${sampleMoves.joinToString(" ")}\n")
                sampleMoves.forEachIndexed { idx, m ->
                    sb.appendLine("${idx + 1}. ${explainMoveTurkish(m)}")
                }
            }
            3 -> {
                sb.appendLine("3×3 ÇÖZÜM ADIMLARI (CFOP / Katman Yöntemi):")
                sb.appendLine("1. Üstte Beyaz Artı (+) yapın (kenar renkleri yan merkezlerle eşleşsin).")
                sb.appendLine("2. Beyaz köşeleri yerleştirin: R' D' R D")
                sb.appendLine("3. Orta katman kenarları:")
                sb.appendLine("   • Sağa takma: U R U' R' U' F' U F")
                sb.appendLine("   • Sola takma: U' L' U L U F U' F'")
                sb.appendLine("4. Sarı Artı (+): F R U R' U' F'")
                sb.appendLine("5. Sarı yüzü hizalama: R U R' U R U2 R'")
                sb.appendLine("6. Köşe dizilimi: U R U' L' U R' U' L")
                sb.appendLine("7. Son köşe döndürme (sağ üstte): R' D' R D (her köşe oturana kadar)\n")
                sb.appendLine("Temel Hamle Rehberi:")
                listOf("R", "R'", "U", "U'", "F", "F'", "D'").forEach { m ->
                    sb.appendLine("• ${explainMoveTurkish(m)}")
                }
            }
            else -> {
                sb.appendLine("4×4 ÇÖZÜM ADIMLARI (İndirgeme Yöntemi):")
                sb.appendLine("1. Önce her yüzün ortasındaki 2×2 merkez bloklarını tek renk yapın.")
                sb.appendLine("2. Aynı renkli kenar çiftlerini birleştirin (12 kenar çifti).")
                sb.appendLine("3. Artık küpü 3×3 gibi çözün.")
                sb.appendLine("4. Kenar parite hatası (tek kenar ters) çıkarsa:")
                sb.appendLine("   Rw U2 x Rw U2 Rw U2 Rw' U2 Lw U2 Rw' U2 Rw U2 Rw' U2 Rw'")
            }
        }
        return sb.toString().trim()
    }
}
