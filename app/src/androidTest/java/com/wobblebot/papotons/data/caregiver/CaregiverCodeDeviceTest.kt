package com.wobblebot.papotons.data.caregiver

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertArrayEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Base64

/**
 * Le PBKDF2 de l'appareil vient de BouncyCastle, pas du SunJCE des tests JVM : mêmes hachés que
 * `CaregiverCodeTest`, calculés hors de l'appli (`hashlib.pbkdf2_hmac`, UTF-8, sel 0..15).
 */
@RunWith(AndroidJUnit4::class)
class CaregiverCodeDeviceTest {
    private val salt = ByteArray(16) { it.toByte() }

    @Test
    fun aFourDigitCodeHashesAsItAlwaysDid() {
        assertArrayEquals(Base64.getDecoder().decode("DeYoezr6dSaLsAb9uAV6ryEuYYoXXcLMGYmPxw3vzJk="), CaregiverCode.hash("4721", salt))
    }

    @Test
    fun aCodeWithLettersHashesItsUtf8Bytes() {
        assertArrayEquals(Base64.getDecoder().decode("O1zvlr1sI4u13J0pYfKs3Sj0sv8fxw4QGsCZ1jI2/Xg="), CaregiverCode.hash("Été 2026!", salt))
    }
}
