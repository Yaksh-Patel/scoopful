package com.yaksh.thali

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.security.InvalidKeyException
import java.security.KeyStoreException
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import javax.crypto.AEADBadTagException

/** Which decrypt failures delete a saved API key: only ones that can never succeed. */
class CloudKeyErrorsTest {

    @Test
    fun aBlobThatCanNeverBeReadIsDropped() {
        assertTrue(CloudKey.unrecoverable(AEADBadTagException("tag mismatch")))
        // Bad base64, or a blob shorter than its IV.
        assertTrue(CloudKey.unrecoverable(IllegalArgumentException("bad base-64")))
    }

    @Test
    fun aPassingKeystoreErrorKeepsTheKey() {
        assertFalse(CloudKey.unrecoverable(ProviderException("keystore daemon busy")))
        assertFalse(CloudKey.unrecoverable(KeyStoreException("not initialised")))
        assertFalse(CloudKey.unrecoverable(UnrecoverableKeyException("failed to load key")))
        assertFalse(CloudKey.unrecoverable(InvalidKeyException("keystore operation failed")))
        assertFalse(CloudKey.unrecoverable(IllegalStateException("keystore not ready")))
        assertFalse(CloudKey.unrecoverable(IOException("io")))
        assertFalse(CloudKey.unrecoverable(RuntimeException()))
    }
}
