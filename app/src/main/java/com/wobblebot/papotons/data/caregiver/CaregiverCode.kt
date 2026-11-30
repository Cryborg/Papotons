package com.wobblebot.papotons.data.caregiver

import java.security.MessageDigest
import java.security.SecureRandom
import java.text.Normalizer
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

const val CAREGIVER_CODE_MIN_LENGTH = 4
const val CAREGIVER_CODE_MAX_LENGTH = 10

private const val HASH_ALGORITHM = "PBKDF2WithHmacSHA256"
private const val HASH_ITERATIONS = 20_000
private const val HASH_LENGTH_BITS = 256
private const val SALT_LENGTH_BYTES = 16
private const val LAST_LATIN_1 = '\u00FF'

private val KEYBOARD_SIGNS = setOf(
    CharCategory.CONNECTOR_PUNCTUATION,
    CharCategory.DASH_PUNCTUATION,
    CharCategory.START_PUNCTUATION,
    CharCategory.END_PUNCTUATION,
    CharCategory.INITIAL_QUOTE_PUNCTUATION,
    CharCategory.FINAL_QUOTE_PUNCTUATION,
    CharCategory.OTHER_PUNCTUATION,
    CharCategory.MATH_SYMBOL,
    CharCategory.CURRENCY_SYMBOL,
    CharCategory.MODIFIER_SYMBOL,
)

// Les emoji vivent aussi dans ces catégories : seuls les signes de Latin-1 (° ² © ®) sont sur un clavier français.
private val LATIN_1_ONLY_SIGNS = setOf(CharCategory.OTHER_SYMBOL, CharCategory.OTHER_NUMBER)

/** Le code tel qu'il est haché : un même code retapé, avec un espace au bord ou un « é » décomposé, donne le même haché. */
fun normalizedCaregiverCode(raw: String): String = Normalizer.normalize(raw.trim(), Normalizer.Form.NFC)

/**
 * Lettres, chiffres 0 à 9, espaces, ponctuation et signes du clavier : ni emoji (paires de
 * substitution, sélecteurs de variante) ni caractère invisible, qui ne se retapent pas à coup sûr.
 */
fun hasAllowedCaregiverCodeCharacters(code: String): Boolean = normalizedCaregiverCode(code).all { character ->
    character == ' ' ||
        character in '0'..'9' ||
        character.isLetter() ||
        character.category in KEYBOARD_SIGNS ||
        (character <= LAST_LATIN_1 && character.category in LATIN_1_ONLY_SIGNS)
}

fun hasValidCaregiverCodeLength(code: String): Boolean =
    normalizedCaregiverCode(code).length in CAREGIVER_CODE_MIN_LENGTH..CAREGIVER_CODE_MAX_LENGTH

fun isValidCaregiverCode(code: String): Boolean = hasValidCaregiverCodeLength(code) && hasAllowedCaregiverCodeCharacters(code)

/**
 * Le code n'est jamais gardé en clair. Le haché ne protège pas un code court d'un essai
 * systématique : il évite seulement de le lire tel quel dans une copie du fichier, et c'est pourquoi
 * les accompagnants ne partent jamais dans une sauvegarde `.obz`.
 */
object CaregiverCode {
    fun newSalt(): ByteArray = ByteArray(SALT_LENGTH_BYTES).also(SecureRandom()::nextBytes)

    fun hash(code: String, salt: ByteArray): ByteArray {
        require(isValidCaregiverCode(code)) { "Invalid caregiver code" }
        return derive(normalizedCaregiverCode(code), salt)
    }

    /**
     * En temps constant ; faux sans lever pour un code mal formé. Sans la règle des caractères : leurs
     * catégories Unicode suivent la version d'Android, et un code accepté hier doit s'ouvrir demain.
     * Une moitié d'emoji collée (substitut isolé) ferait lever l'encodage UTF-8 de l'appareil ; aucun
     * code accepté n'en a jamais contenu.
     */
    fun matches(code: String, salt: ByteArray, expectedHash: ByteArray): Boolean {
        val normalized = normalizedCaregiverCode(code)
        return hasValidCaregiverCodeLength(normalized) &&
            normalized.none(Char::isSurrogate) &&
            MessageDigest.isEqual(derive(normalized, salt), expectedHash)
    }

    private fun derive(normalizedCode: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(normalizedCode.toCharArray(), salt, HASH_ITERATIONS, HASH_LENGTH_BITS)
        try {
            return SecretKeyFactory.getInstance(HASH_ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
