package com.dannx.walls.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * El cifrador real contra el Android Keystore del emulador: ida y vuelta,
 * IV distinto por cifrado y rechazo de valores alterados. Corre en el job
 * instrumentado de CI (tags o dispatch manual), nunca en la PR común.
 */
@RunWith(AndroidJUnit4::class)
class KeystoreSessionCipherTest {

    private val cipher = KeystoreSessionCipher()

    @Test
    fun roundTrip() {
        val stored = cipher.encrypt("un-token-de-prueba")

        assertTrue(stored.startsWith("v1:"))
        assertFalse(stored.contains("un-token-de-prueba"))
        assertEquals("un-token-de-prueba", cipher.decrypt(stored))
    }

    @Test
    fun cadaCifradoUsaUnIvDistinto() {
        val first = cipher.encrypt("mismo-valor")
        val second = cipher.encrypt("mismo-valor")

        assertNotEquals(first, second)
        assertEquals("mismo-valor", cipher.decrypt(first))
        assertEquals("mismo-valor", cipher.decrypt(second))
    }

    @Test
    fun unValorAlteradoNoSeDescifra() {
        val stored = cipher.encrypt("un-token-de-prueba")
        val tampered = stored.dropLast(2) + if (stored.endsWith("A")) "B" else "A"

        assertNull(cipher.decrypt(tampered))
    }

    @Test
    fun unValorSinPrefijoNoSeDescifraComoCiphertext() {
        assertNull(cipher.decrypt("texto-plano-sin-prefijo"))
        assertNull(cipher.decrypt("v1:sin-separador"))
    }
}
